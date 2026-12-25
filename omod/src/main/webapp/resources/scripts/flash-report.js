/* Copies text to the clipboard, with a fallback for plain-http pages; shows "Copied" on the button. */
function copyFlashText(text, button) {
    var done = function () {
        if (!button) return;
        var label = button.textContent;
        button.textContent = 'Copied';
        setTimeout(function () { button.textContent = label; }, 1800);
    };
    var fallback = function () {
        var area = document.createElement('textarea');
        area.value = text;
        area.setAttribute('readonly', 'readonly');
        area.style.position = 'fixed';
        area.style.top = '-1000px';
        document.body.appendChild(area);
        area.select();
        try { document.execCommand('copy'); } catch (e) {}
        document.body.removeChild(area);
        done();
    };
    if (navigator.clipboard && window.isSecureContext) navigator.clipboard.writeText(text).then(done, fallback);
    else fallback();
}

function filterFlashCards(text) {
    var q = (text || '').toLowerCase().trim();
    var cards = document.querySelectorAll('.ph-flash-card');
    for (var i = 0; i < cards.length; i++)
        cards[i].style.display = !q || cards[i].getAttribute('data-search').indexOf(q) >= 0 ? '' : 'none';
}

function toggleAllFlashCards(open) {
    var cards = document.querySelectorAll('.ph-flash-card');
    for (var i = 0; i < cards.length; i++) if (cards[i].style.display !== 'none') cards[i].open = open;
}
