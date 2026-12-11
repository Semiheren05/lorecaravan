package com.semiheren.lorecaravan.engagement.internal.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentRef;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentSection;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentView;
import com.semiheren.lorecaravan.engagement.internal.entity.Comment;
import com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus;
import com.semiheren.lorecaravan.engagement.internal.exception.EngagementException;
import com.semiheren.lorecaravan.engagement.internal.exception.EngagementException.Reason;
import com.semiheren.lorecaravan.engagement.internal.repository.CommentRepository;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;
import com.semiheren.lorecaravan.shared.web.PageParams;

/** Comments (one level of replies) on any content type. */
@Service
public class CommentService {

    public static final int PAGE_SIZE = 20;
    public static final int MAX_BODY = 5000;

    private static final Logger log = LoggerFactory.getLogger(CommentService.class);

    private final CommentRepository commentRepository;
    private final TargetRegistry registry;
    private final AccountApi accountApi;
    private final MarkdownRenderer markdown;

    public CommentService(CommentRepository commentRepository, TargetRegistry registry, AccountApi accountApi,
            MarkdownRenderer markdown) {
        this.commentRepository = commentRepository;
        this.registry = registry;
        this.accountApi = accountApi;
        this.markdown = markdown;
    }

    /** One page of top-level comments with their replies. The content must be visible (otherwise 404). */
    @Transactional(readOnly = true)
    public CommentSection section(TargetType type, long targetId, String pageRaw, CurrentUser viewer) {
        TargetInfo info = registry.requireVisible(type, targetId);
        int page = PageParams.page(pageRaw);
        Page<Comment> top = commentRepository.findTopLevel(type, targetId, PageRequest.of(page, PAGE_SIZE));
        List<Comment> topLevel = top.getContent();
        List<Comment> replies = topLevel.isEmpty() ? List.of()
                : commentRepository.findReplies(topLevel.stream().map(Comment::getId).toList());

        Set<Long> authorIds = new HashSet<>();
        topLevel.forEach(c -> addAuthor(authorIds, c));
        replies.forEach(c -> addAuthor(authorIds, c));
        Map<Long, String> names = accountApi.usernamesByIds(authorIds);
        Map<Long, List<Comment>> repliesByParent = replies.stream()
                .collect(Collectors.groupingBy(Comment::getParentId));

        List<CommentView> views = new ArrayList<>();
        for (Comment comment : topLevel) {
            List<CommentView> replyViews = repliesByParent.getOrDefault(comment.getId(), List.of()).stream()
                    .map(r -> view(r, names, viewer, List.of())).toList();
            views.add(view(comment, names, viewer, replyViews));
        }
        long total = commentRepository.countVisibleOf(type, targetId);
        return new CommentSection(type.path(), targetId, info.url(), views, top.getNumber(), top.getTotalPages(),
                total);
    }

    @Transactional
    public CommentRef post(CurrentUser user, TargetType type, long targetId, String body, String parentRaw) {
        TargetInfo info = registry.requireVisible(type, targetId);
        String text = validBody(body);
        Long parentId = null;
        Long requested = parseId(parentRaw);
        if (requested != null) {
            Comment parent = commentRepository.findById(requested)
                    .filter(p -> p.getTargetType() == type && p.getTargetId() == targetId
                            && p.getStatus() != CommentStatus.HIDDEN)
                    .orElseThrow(() -> new NotFoundException("Parent comment not found"));
            // only one level of replies: a reply to a reply is attached to the top-level comment
            parentId = parent.getParentId() != null ? parent.getParentId() : parent.getId();
        }
        Comment saved = commentRepository.save(new Comment(type, targetId, user.id(), parentId, text));
        log.info("Comment posted: commentId={} type={} id={} userId={}", saved.getId(), type, targetId, user.id());
        return new CommentRef(type, targetId, info.url());
    }

    @Transactional
    public CommentRef edit(CurrentUser user, long commentId, String body) {
        Comment comment = visibleComment(commentId);
        registry.requireVisible(comment.getTargetType(), comment.getTargetId());
        if (comment.getAuthorId() == null || comment.getAuthorId() != user.id()) {
            throw new ForbiddenException("Only the author may edit a comment");
        }
        comment.edit(validBody(body));
        log.info("Comment edited: commentId={} userId={}", commentId, user.id());
        return refOf(comment);
    }

    @Transactional
    public CommentRef delete(CurrentUser user, long commentId) {
        Comment comment = visibleComment(commentId);
        boolean author = comment.getAuthorId() != null && comment.getAuthorId() == user.id();
        if (!author && !isModerator(user)) {
            throw new ForbiddenException("Not allowed to delete this comment");
        }
        if (!isModerator(user)) {
            // authors cannot touch comments of content that is no longer visible; moderators can clean up
            registry.requireVisible(comment.getTargetType(), comment.getTargetId());
        }
        comment.markDeleted();
        log.info("Comment deleted: commentId={} userId={} moderator={}", commentId, user.id(), !author);
        return refOf(comment);
    }

    /** Where the comment lives (for re-rendering the comment section). */
    @Transactional(readOnly = true)
    public CommentRef refOf(long commentId) {
        return refOf(visibleComment(commentId));
    }

    private Comment visibleComment(long id) {
        return commentRepository.findById(id).filter(c -> c.getStatus() == CommentStatus.VISIBLE)
                .orElseThrow(() -> new NotFoundException("Comment not found"));
    }

    private CommentRef refOf(Comment comment) {
        String url = registry.resolverFor(comment.getTargetType()).resolve(comment.getTargetId())
                .map(TargetInfo::url).orElse("/");
        return new CommentRef(comment.getTargetType(), comment.getTargetId(), url);
    }

    private static String validBody(String body) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) {
            throw new EngagementException(Reason.EMPTY_BODY);
        }
        if (text.length() > MAX_BODY) {
            throw new EngagementException(Reason.BODY_TOO_LONG);
        }
        return text;
    }

    private static Long parseId(String raw) {
        if (raw == null || raw.isBlank() || !raw.trim().matches("\\d{1,18}")) {
            return null;
        }
        return Long.valueOf(raw.trim());
    }

    private static void addAuthor(Collection<Long> ids, Comment comment) {
        if (comment.getAuthorId() != null) {
            ids.add(comment.getAuthorId());
        }
    }

    private static boolean isModerator(CurrentUser user) {
        return user.hasRole("MODERATOR") || user.hasRole("ADMIN");
    }

    private CommentView view(Comment comment, Map<Long, String> names, CurrentUser viewer,
            List<CommentView> replies) {
        boolean deleted = comment.getStatus() == CommentStatus.DELETED;
        boolean author = viewer != null && comment.getAuthorId() != null && comment.getAuthorId() == viewer.id();
        boolean canEdit = author && !deleted;
        boolean canDelete = !deleted && viewer != null && (author || isModerator(viewer));
        String authorName = comment.getAuthorId() == null ? null : names.get(comment.getAuthorId());
        return new CommentView(comment.getId(), authorName,
                deleted ? "" : markdown.render(comment.getBody(), MAX_BODY), canEdit ? comment.getBody() : null,
                comment.getCreatedAt(), comment.getEditedAt(), deleted, canEdit, canDelete, replies);
    }
}
