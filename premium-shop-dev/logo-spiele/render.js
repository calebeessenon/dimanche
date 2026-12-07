const { chromium } = require('playwright'); const fs = require('fs');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage(); const O = __dirname + '/out/';
  const shot = async (file, out, w, h) => {
    await p.setContent('<style>body{margin:0;background:transparent}</style>' + fs.readFileSync(O + file, 'utf8'));
    const el = await p.$('svg'); await el.evaluate((n, [w, h]) => { n.setAttribute('width', w); n.setAttribute('height', h); }, [w, h]);
    await el.screenshot({ path: O + out, omitBackground: true });
  };
  for (const s of [16, 32, 48, 180, 512]) await shot('spiele-icone.svg', `spiele-icone-${s}.png`, s, s);
  for (const v of ['logo', 'logo-blanc']) {
    const w = +fs.readFileSync(O + `spiele-${v}.svg`, 'utf8').match(/width="(\d+)"/)[1];
    await shot(`spiele-${v}.svg`, `spiele-${v}.png`, w * 3, 384);
  }
  await b.close();
})();
