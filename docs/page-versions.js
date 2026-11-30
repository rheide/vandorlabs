/* Find tagged copies of this page, including releases published after this file was written. */
(async function () {
    const picker = document.querySelector('select[data-version-page]');
    const handbook = document.querySelector('[data-handbook]');
    if (handbook && location.hostname !== 'htmlpreview.github.io') handbook.href = 'index.html';
    const filename = picker.dataset.versionPage;
    const project = 'rheide/vandorlabs';
    const api = 'https://api.github.com/repos/' + project;
    const preview = ref => 'https://htmlpreview.github.io/?https://github.com/' + project
        + '/blob/' + encodeURIComponent(ref) + '/docs/' + filename;
    const match = (location.search + location.pathname).match(/\/blob\/([^/]+)\/docs\//);
    const current = match ? decodeURIComponent(match[1]) : 'master';
    function option(ref) {
        const entry = new Option(ref === 'master' ? 'Latest (master)' : ref, ref);
        picker.add(entry);
        if (ref === current) picker.value = ref;
    }
    if (current !== 'master') option(current);
    picker.addEventListener('change', () => location.assign(preview(picker.value)));
    try {
        const tags = [];
        for (let page = 1; ; page++) {
            const response = await fetch(api + '/tags?per_page=100&page=' + page);
            if (!response.ok) throw new Error('Tags unavailable');
            const batch = await response.json();
            // Both pages first appeared during 3.x. Check each candidate for the actual file.
            tags.push(...batch.map(tag => tag.name).filter(name => /^\d+\.\d+(?:\.\d+)?(?:-[\w.-]+)?$/.test(name)
                && parseInt(name, 10) >= 3 && name !== current));
            if (batch.length < 100) break;
        }
        const present = await Promise.all(tags.map(async ref => {
            const response = await fetch(api + '/contents/docs/' + filename + '?ref=' + encodeURIComponent(ref), {method:'HEAD'});
            if (response.status === 404) return null;
            if (!response.ok) throw new Error('Page history unavailable');
            return ref;
        }));
        present.filter(Boolean).sort((a,b) => b.localeCompare(a, 'en', {numeric:true})).forEach(option);
        if (picker.length === 1) picker.add(new Option('No tagged editions yet', ''));
    } catch (_) {
        picker.add(new Option('Tagged editions unavailable', ''));
    }
    for (const entry of picker.options) if (!entry.value) entry.disabled = true;
})();
