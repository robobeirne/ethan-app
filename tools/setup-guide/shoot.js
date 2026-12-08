const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 1080, height: 1350 }, deviceScaleFactor: 1 });
  await p.goto('file://' + process.cwd() + '/guide.html'); await p.waitForTimeout(500);
  const cards = await p.$$('section.card');
  for (let i = 0; i < cards.length; i++) await cards[i].screenshot({ path: `out/ethan-aura-guide-${String(i).padStart(2,'0')}.png` });
  await b.close();
})();
