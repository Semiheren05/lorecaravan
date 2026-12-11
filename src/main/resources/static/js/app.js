// Adds the CSRF token (rendered into <meta> tags by the layout) to every HTMX request.
document.addEventListener('htmx:configRequest', function (event) {
    var token = document.querySelector('meta[name="_csrf"]');
    var header = document.querySelector('meta[name="_csrf_header"]');
    if (token && header && token.content && header.content) {
        event.detail.headers[header.content] = token.content;
    }
});

// HTMX 2 does not swap 4xx responses. Errors that the server routed to the flash area (HX-Retarget: #flash)
// are shown anyway.
document.addEventListener('htmx:beforeSwap', function (event) {
    var xhr = event.detail.xhr;
    if (xhr && xhr.status >= 400 && xhr.status < 500 && xhr.getResponseHeader('HX-Retarget') === '#flash') {
        event.detail.shouldSwap = true;
        event.detail.isError = false;
    }
});
