// Adds the CSRF token (rendered into <meta> tags by the layout) to every HTMX request.
document.addEventListener('htmx:configRequest', function (event) {
    var token = document.querySelector('meta[name="_csrf"]');
    var header = document.querySelector('meta[name="_csrf_header"]');
    if (token && header && token.content && header.content) {
        event.detail.headers[header.content] = token.content;
    }
});
