(function() {
    const results = [];
    const seen = new Set();

    // Cac class pho bien tren giao dien he thong Xoilac
    const candidates = document.querySelectorAll(
        '.grid-matches__item, .match-item, .card-match, [class*="match-card"], [class*="match_item"], article'
    );

    let cards = Array.from(candidates);
    if (cards.length === 0) {
        // Tu dong nhan dien khoi the tran dau dua theo nut XEM NGAY / BLV va 2 logo CLB
        const allDivs = Array.from(document.querySelectorAll('div, li'));
        cards = allDivs.filter(el => {
            const txt = (el.innerText || '');
            const imgs = el.querySelectorAll('img');
            return (txt.includes('XEM NGAY') || txt.includes('BLV')) &&
                   imgs.length >= 2 && imgs.length <= 6 &&
                   el.clientHeight > 85 && el.clientHeight < 380;
        });
    }

    cards.forEach((card) => {
        const rawText = (card.innerText || '').trim();
        if (!rawText || seen.has(rawText)) return;

        const aTag = card.tagName === 'A' ? card : card.querySelector('a[href]');
        const href = aTag ? aTag.href : window.location.href;

        const imgs = Array.from(card.querySelectorAll('img'))
            .map(img => img.currentSrc || img.src || img.getAttribute('data-src') || '')
            .filter(src => src && !src.includes('data:image/svg'));

        const timeMatch = rawText.match(/\b\d{1,2}:\d{2}\s*-\s*\d{1,2}\/\d{1,2}\b/) ||
                          rawText.match(/\b\d{1,2}:\d{2}\b/);
        const scoreMatch = rawText.match(/\b\d+\s*-\s*\d+\b/);
        const isLive = /ĐANG TRỰC TIẾP|ĐANG LIVE|\bLIVE\b/i.test(rawText);

        const lines = rawText.split(/\n+/).map(s => s.trim()).filter(Boolean);
        const blvLine = lines.find(l => /BLV/i.test(l)) || 'BLV TRỰC TIẾP';

        const cleanLines = lines.filter(l =>
            !/ĐANG TRỰC TIẾP|XEM NGAY|BLV|SẮP DIỄN RA/i.test(l) &&
            !/^\d+\s*-\s*\d+$/.test(l) &&
            !/^\d{1,2}:\d{2}/.test(l)
        );

        if (cleanLines.length >= 2) {
            seen.add(rawText);
            const league = cleanLines.length >= 3 ? cleanLines[0] : 'Giải bóng đá';
            const home = cleanLines.length >= 3 ? cleanLines[1] : cleanLines[0];
            const away = cleanLines.length >= 3 ? cleanLines[2] : cleanLines[1];

            results.push({
                league: league,
                isLive: isLive,
                timeDate: timeMatch ? timeMatch[0] : '',
                homeName: home,
                homeLogo: imgs[0] || '',
                awayName: away,
                awayLogo: imgs[1] || imgs[0] || '',
                scoreText: scoreMatch ? scoreMatch[0] : (isLive ? '0 - 0' : 'VS'),
                commentators: blvLine,
                matchUrl: href
            });
        }
    });

    return JSON.stringify(results);
})();
