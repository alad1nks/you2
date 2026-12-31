// Never send the link to another site or include the token in an app request.
(() => {
  const { pathname, search, hash } = location;
  if (search || hash || !/^\/nfc\/[A-Za-z0-9_-]{43}$/.test(pathname)) return;
  const button = document.getElementById('web');
  const probe = (url, mime) => fetch(url, { method: 'HEAD', redirect: 'error', cache: 'no-store' })
    .then(response => response.ok && mime.test(response.headers.get('content-type')));
  Promise.all([
    probe('/app/index.html', /^text\/html\b/i),
    probe('/app/webApp.js', /^(application|text)\/(x-)?javascript\b/i),
  ])
    .then(results => {
      if (!results.every(Boolean)) return;
      button.onclick = () => location.replace('/app/#' + pathname.slice(1));
      button.hidden = false;
    })
    .catch(() => {}); // The standalone mobile fallback can be deployed without the Web bundle.
})();
