(function() {
    const selectors = [
        '.ads', '[id*="ads"]', '[class*="banner"]', '.popup',
        '.modal-backdrop', '.catfish', 'header', 'footer', '.chat-box'
    ];
    selectors.forEach(s => {
        document.querySelectorAll(s).forEach(el => {
            el.style.display = 'none';
        });
    });
    const video = document.querySelector('video, iframe');
    if (video) {
        video.scrollIntoView({ behavior: 'instant', block: 'center' });
    }
})();
