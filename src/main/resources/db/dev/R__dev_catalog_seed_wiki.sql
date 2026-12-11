-- Development sample data for the wiki (dev profile only; idempotent).
-- The file name sorts after R__dev_catalog_seed.sql and R__dev_catalog_seed_build.sql on purpose: repeatable
-- migrations run in description order and this script needs the sample games and the sample user.
-- All text below is original sample text written for development; none of it is copied from another wiki.

INSERT INTO users (username, email, password_hash, email_verified, status)
VALUES ('seed_user', 'seed_user@seed.invalid', '!seed-account-cannot-log-in', true, 'ACTIVE')
ON CONFLICT DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, 1 FROM users u WHERE u.username = 'seed_user'
ON CONFLICT DO NOTHING;

-- A page is seeded once: when its (game, slug) row exists already, nothing happens for that page.
DO $seed$
DECLARE
    rec       record;
    v_user    bigint;
    v_game    bigint;
    v_page    bigint;
    v_rev     bigint;
    v_content text;
BEGIN
    SELECT id INTO v_user FROM users WHERE username = 'seed_user';
    IF v_user IS NULL THEN
        RETURN;
    END IF;

    FOR rec IN
        SELECT * FROM (VALUES
            -- Stardew Valley -------------------------------------------------------------------------------
            ('stardew-valley', 'farming', 'Farming', 12,
             $md$Farming is the heart of the game. Each day you water your crops, harvest what is ready and plant again.

Crops belong to one or more [[Seasons|seasons]]. When the season ends, crops that do not like the next one wither, so plan ahead.

See also [[Fishing]] and [[Mines]] for other ways to earn money.

[[Category:Core activities]]$md$,
             $md$Farming is the heart of the game. Each day you water your crops, harvest what is ready and plant again.

## Planning

Crops belong to one or more [[Seasons|seasons]]. When the season ends, crops that do not like the next one wither, so plan ahead.

## Tips

- Keep a few spare seeds for the first day of a new season.
- Group crops by harvest time to keep your days simple.

See also [[Fishing]] and [[Mines]] for other ways to earn money.

[[Category:Core activities]]
[[Category:Beginner guides]]$md$,
             $md$Farming is the heart of the game. Each day you water your crops, harvest what is ready and plant again.

## Planning

Crops belong to one or more [[Seasons|seasons]]. When the season ends, crops that do not like the next one wither, so plan ahead.

## Tips

- Keep a few spare seeds for the first day of a new season.
- Group crops by harvest time to keep your days simple.
- Keep notes of what you planted where.

See also [[Fishing]] and [[Mines]] for other ways to earn money.

[[Category:Core activities]]
[[Category:Beginner guides]]$md$),
            ('stardew-valley', 'seasons', 'Seasons', 11,
             $md$The year has four seasons. Each one changes the crops you can grow, the fish you can catch and the events in town.

Check the calendar every morning: some days are festivals and the shops may be closed. Your [[Farming]] plans should follow the calendar.

[[Category:Core activities]]
[[Category:Beginner guides]]$md$, NULL::text, NULL::text),
            ('stardew-valley', 'villagers', 'Villagers', 10,
             $md$The valley is full of villagers with their own routines. Talking to them every day makes them like you more.

Gifts help too, but everybody has different tastes. Pay attention to how a villager reacts.$md$,
             $md$The valley is full of villagers with their own routines. Talking to them every day makes them like you more.

Gifts help too, but everybody has different tastes. Pay attention to how a villager reacts.

Festivals in each [[Seasons|season]] are a good moment to meet everybody at once.

[[Category:Community]]$md$, NULL::text),
            ('stardew-valley', 'fishing', 'Fishing', 9,
             $md$Fishing is a relaxed way to earn money. Different fish live in different places and appear in different [[Seasons|seasons]].

A small timing mini game decides whether you land the fish. Practice makes it easy.

[[Category:Core activities]]$md$, NULL::text, NULL::text),
            ('stardew-valley', 'mines', 'Mines', 8,
             $md$The mines below the mountain hold ore, gems and monsters. Bring food and tools, and leave before you run out of energy.

Mining is a good partner of [[Farming]]: the ore you find helps you upgrade your tools.

[[Category:Core activities]]$md$, NULL::text, NULL::text),
            -- Hollow Knight --------------------------------------------------------------------------------
            ('hollow-knight', 'hallownest', 'Hallownest', 12,
             $md$Hallownest is the large underground kingdom where the story takes place. It is split into many regions, each with its own mood, music and dangers.

Exploration is not linear. New abilities open paths that were closed before, so revisit old places often. Rest points are described on [[Benches and resting]].

[[Category:World]]$md$,
             $md$Hallownest is the large underground kingdom where the story takes place. It is split into many regions, each with its own mood, music and dangers.

## Exploring

Exploration is not linear. New abilities open paths that were closed before, so revisit old places often. Rest points are described on [[Benches and resting]].

## Danger

Enemies get tougher the deeper you go. Learn the basics in [[Combat basics]] before you push on.

[[Category:World]]$md$, NULL::text),
            ('hollow-knight', 'combat-basics', 'Combat basics', 11,
             $md$Combat is built on a short melee weapon and a few special moves. Watch the enemy, strike when it is safe and step back.

Magic needs a resource that you gain by hitting enemies. You can also spend it to heal. Equipment slots described on [[Charms]] let you adjust your style.

[[Category:Gameplay]]$md$, NULL::text, NULL::text),
            ('hollow-knight', 'charms', 'Charms', 10,
             $md$Charms are small items that change how you play. You can only equip a limited number at once, and strong charms cost more.

Try different combinations. A setup that works for one boss may be a poor choice for exploring. See [[Combat basics]] for the ideas behind them.

Some bosses are still missing from this wiki, for example [[Bosses]].

[[Category:Gameplay]]
[[Category:Items]]$md$, NULL::text, NULL::text),
            ('hollow-knight', 'benches-and-resting', 'Benches and resting', 9,
             $md$Benches are the places where you can rest. Resting restores health and resets most enemies in the area.

When you die you return to the last bench you used, so rest often in new areas. The map of [[Hallownest]] shows the benches you found.

[[Category:World]]
[[Category:Gameplay]]$md$, NULL::text, NULL::text),
            -- Black Desert ---------------------------------------------------------------------------------
            ('black-desert', 'life-skills', 'Life skills', 12,
             $md$Life skills are the non combat activities of the game: [[Gathering]], cooking, crafting and [[Trading]]. They run beside combat and make money in a different way.

You can focus on one or two life skills first and add others later.

[[Category:Life skills]]$md$,
             $md$Life skills are the non combat activities of the game: [[Gathering]], cooking, crafting and [[Trading]]. They run beside combat and make money in a different way.

## Where to start

You can focus on one or two life skills first and add others later. Gathering is easy to begin with because you need very little equipment.

## Combat

Life skills do not replace fighting. Read [[Combat classes]] for the other half of the game.

[[Category:Life skills]]
[[Category:Beginner guides]]$md$, NULL::text),
            ('black-desert', 'gathering', 'Gathering', 11,
             $md$Gathering means collecting materials from the world: plants, wood, ore and more. Better tools gather faster and give extra materials.

The materials feed other [[Life skills]] such as cooking and crafting.

[[Category:Life skills]]$md$, NULL::text, NULL::text),
            ('black-desert', 'trading', 'Trading', 10,
             $md$Trading is about buying goods in one place and selling them in another. Distance, timing and the weight you carry all matter.

It is a calm [[Life skills|life skill]] that rewards planning more than reflexes.

[[Category:Life skills]]$md$, NULL::text, NULL::text),
            ('black-desert', 'combat-classes', 'Combat classes', 9,
             $md$Every character picks a class with its own weapons and skills. Some classes prefer close combat, others fight from range.

Choose the class whose rhythm you enjoy. Between fights you can relax with [[Gathering]].

[[Category:Combat]]$md$, NULL::text, NULL::text)
        ) AS t (game_slug, slug, title, age_days, content_v1, content_v2, content_v3)
    LOOP
        SELECT id INTO v_game FROM games WHERE slug = rec.game_slug;
        CONTINUE WHEN v_game IS NULL;

        INSERT INTO wiki_pages (game_id, slug, title, status, created_at, updated_at)
        VALUES (v_game, rec.slug, rec.title, 'PUBLISHED', now() - (rec.age_days || ' days')::interval,
                now() - (rec.age_days || ' days')::interval)
        ON CONFLICT (game_id, slug) DO NOTHING
        RETURNING id INTO v_page;
        CONTINUE WHEN v_page IS NULL;

        v_content := rec.content_v1;
        INSERT INTO wiki_revisions (page_id, author_id, title, content_md, summary, status, reviewer_id,
                                    created_at, reviewed_at)
        VALUES (v_page, v_user, rec.title, rec.content_v1, 'First version', 'APPROVED', v_user,
                now() - (rec.age_days || ' days')::interval, now() - (rec.age_days || ' days')::interval)
        RETURNING id INTO v_rev;

        IF rec.content_v2 IS NOT NULL THEN
            INSERT INTO wiki_revisions (page_id, author_id, base_revision_id, title, content_md, summary, status,
                                        reviewer_id, created_at, reviewed_at)
            VALUES (v_page, v_user, v_rev, rec.title, rec.content_v2, 'Added sections and links', 'APPROVED', v_user,
                    now() - ((rec.age_days - 3) || ' days')::interval, now() - ((rec.age_days - 3) || ' days')::interval)
            RETURNING id INTO v_rev;
            v_content := rec.content_v2;
        END IF;

        UPDATE wiki_pages SET current_revision_id = v_rev WHERE id = v_page;

        -- Categories from the published text, with the same slug rule as the application
        INSERT INTO wiki_page_categories (page_id, category_slug, category_name)
        SELECT v_page, trim(both '-' from regexp_replace(lower(trim(m[1])), '[^a-z0-9]+', '-', 'g')), trim(m[1])
        FROM regexp_matches(v_content, '\[\[Category:([^\]|]+)\]\]', 'g') AS m
        ON CONFLICT DO NOTHING;

        -- One pending edit (waits in the approval queue): a third version of the Stardew Valley farming page
        IF rec.content_v3 IS NOT NULL THEN
            INSERT INTO wiki_revisions (page_id, author_id, base_revision_id, title, content_md, summary, status,
                                        created_at)
            VALUES (v_page, v_user, v_rev, rec.title, rec.content_v3, 'Added a tip about notes', 'PENDING', now());
        END IF;
    END LOOP;
END
$seed$;
