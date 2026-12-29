// Each card as a picture, and all of them as one PDF.
const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 1080, height: 1350 }, deviceScaleFactor: 1 });
  await p.goto('file://' + process.cwd() + '/guide.html'); await p.evaluate(() => document.fonts.ready);
  const cards = await p.$$('section.card');
  // A card holds a fixed page. Words that run past its foot are a fault of the guide, so the build stops there.
  const over = await p.$$eval('section.card', c => c.map((x, i) => [i, x.scrollHeight - x.clientHeight, ...[...x.querySelectorAll('.vis')].map(v => v.scrollHeight - v.clientHeight)]).filter(x => x.slice(1).some(n => n > 2)));
  if (over.length) console.error('Cards too full (card, over by):', JSON.stringify(over));
  for (let i = 0; i < cards.length; i++) await cards[i].screenshot({ path: `out/ethan-aura-${String(i).padStart(2, '0')}.png` });
  await p.pdf({ path: 'out/ethan-aura-guide.pdf', width: '1080px', height: '1350px', printBackground: true });
  await b.close();
  if (over.length) process.exit(1);
})();
