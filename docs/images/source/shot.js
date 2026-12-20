// Rend les maquettes (build/apercu.html) et les schémas (diag.html) en images dans docs/images/.
const {chromium}=require('playwright');
const path=require('path');
const here=__dirname, out=path.join(here,'..');
(async()=>{
  const b=await chromium.launch();
  const p=await b.newPage({deviceScaleFactor:2,viewport:{width:1700,height:1000}});
  await p.goto('file://'+path.join(here,'build','apercu.html'));
  await (await p.$('.hero')).screenshot({path:path.join(out,'apercu.jpg'),type:'jpeg',quality:88});
  await p.goto('file://'+path.join(here,'diag.html'));
  await (await p.$('#archi')).screenshot({path:path.join(out,'architecture.png')});
  await (await p.$('#flux')).screenshot({path:path.join(out,'rom-et-save.png')});
  await b.close();
})();
