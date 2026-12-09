// Optional enhancement: show the latest version and APK size from the GitHub API.
// The page works fully without this script; download links never depend on it.
(function () {
  "use strict";

  // Links are filled in at deploy time (see .github/workflows/pages.yml). When previewing the
  // raw file locally, the placeholder is still there, so do nothing.
  var apk = document.querySelector("[data-apk]");
  if (!apk) return;
  var m = apk.getAttribute("href").match(/github\.com\/([^/]+\/[^/]+)\/releases/);
  if (!m || m[1].indexOf("__") !== -1) return;
  var repo = m[1];

  var meta = document.getElementById("release-meta");
  if (!meta || !window.fetch) return;

  fetch("https://api.github.com/repos/" + repo + "/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (rel) {
      if (!rel || !rel.tag_name) return;
      var asset = (rel.assets || []).filter(function (a) { return a.name === "Plainpage.apk"; })[0];
      var parts = [document.createTextNode("Version " + rel.tag_name.replace(/^v/, ""))];
      if (asset) parts.push(document.createTextNode(" · " + Math.round(asset.size / 1048576) + " MB"));
      if (rel.published_at) {
        var d = new Date(rel.published_at);
        parts.push(document.createTextNode(" · " + d.toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" })));
      }
      var link = document.createElement("a");
      link.href = rel.html_url;
      link.textContent = "release notes and checksums";
      parts.push(document.createTextNode(" · "), link);
      meta.textContent = "";
      parts.forEach(function (n) { meta.appendChild(n); });
    })
    .catch(function () { /* keep the static text */ });
})();
