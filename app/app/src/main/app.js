const money=n=>Number(n).toLocaleString('it-IT',{style:'currency',currency:'EUR',maximumFractionDigits:0});
async function api(path){const r=await fetch(path,{cache:'no-store'});if(!r.ok)throw new Error('Connessione non riuscita');return r.json();}
function text(id,value){const el=document.getElementById(id);if(el)el.textContent=value;}
let current=null;
function drawRemote(s){
 current=s;text('msg',s.message);
 text('chosen',s.chosen>0?`PACCO DELLA SQUADRA: ${s.chosen}`:'Nessun pacco scelto');
 text('instruction',s.action==='chooseSwap'?'Scegliete il nuovo pacco della squadra':s.chosen>0?'Toccate i pacchi da aprire':'Scegliete il pacco della squadra');
 const b=document.getElementById('board');b.replaceChildren();
 s.boxes.forEach(x=>{
  const btn=document.createElement('button');btn.className='box remote-box'+(x.opened?' opened':'')+(x.main?' own':'');
  btn.textContent=x.opened?money(x.prize):(x.main?'★ '+x.n:String(x.n));
  if(s.action==='chooseSwap') btn.disabled=s.ended||x.opened||x.main;
  else btn.disabled=s.ended||!!s.action||x.opened||(s.chosen===0?false:x.main);
  btn.onclick=()=>s.action==='chooseSwap'?swapChoose(x.n):(s.chosen===0?chooseBox(x.n):openBox(x.n));
  b.appendChild(btn);
 });
 const p=document.getElementById('offerPanel');p.hidden=!(s.action==='offer'||s.action==='swap'||s.action==='final');
 const title=p.querySelector('.eyebrow'),value=document.getElementById('offer'),a=p.querySelector('.accept'),r=p.querySelector('.reject');
 if(s.action==='offer'){title.textContent='IL DOTTORE OFFRE';value.textContent=money(s.offer);a.textContent='ACCETTA L’OFFERTA';r.textContent='RIFIUTA';a.onclick=()=>decision(1);r.onclick=()=>decision(0);r.hidden=false;}
 else if(s.action==='swap'){title.textContent='IL DOTTORE PROPONE IL CAMBIO';value.textContent='Volete cambiare il vostro pacco?';a.textContent='ACCETTA IL CAMBIO';r.textContent='TENGO IL MIO PACCO';a.onclick=()=>swap(1);r.onclick=()=>swap(0);r.hidden=false;}
 else if(s.action==='final'){title.textContent='ULTIMO PACCO';value.textContent='È il momento della rivelazione finale!';a.textContent='APRI IL MIO PACCO';r.hidden=true;a.onclick=()=>finalReveal();}
 else {r.hidden=false;}
}
function drawTV(s){
 current=s;text('msg',s.message);
 text('chosen',s.chosen>0?`${s.contestant||'SQUADRA'} — PACCO: ${s.chosen}`:'PACCO DELLA SQUADRA: —');
 const b=document.getElementById('board');b.replaceChildren();
 s.boxes.forEach(x=>{const d=document.createElement('div');d.className='box tv-box'+(x.opened?' opened':'')+(x.main?' own':'');d.textContent=x.opened?money(x.prize):(x.main?'★ '+x.n:String(x.n));b.appendChild(d);});
 const p=document.getElementById('prizes');p.replaceChildren();s.left.forEach(v=>{const d=document.createElement('div');d.className='prize';d.textContent=money(v);p.appendChild(d);});
 text('offer',s.action==='offer'?`OFFERTA DEL DOTTORE: ${money(s.offer)}`:s.action==='swap'?'IL DOTTORE PROPONE IL CAMBIO!':s.action==='chooseSwap'?'SCEGLIETE IL NUOVO PACCO SUL TELEFONO':s.action==='final'?'RIVELAZIONE FINALE!':s.ended&&s.finalPrize!=null?`PREMIO FINALE: ${money(s.finalPrize)}`:'');
}
async function chooseBox(n){try{drawRemote(await api('/api/choose?n='+n));}catch(e){text('msg',e.message);}}
async function openBox(n){try{drawRemote(await api('/api/open?n='+n));}catch(e){text('msg',e.message);}}
async function newGame(){const name=encodeURIComponent(document.getElementById('contestant').value.trim());const team=document.getElementById('teamSize').value;try{drawRemote(await api('/api/new?name='+name+'&team='+team));}catch(e){text('msg',e.message);}}
async function decision(yes){try{drawRemote(await api('/api/decision?yes='+yes));}catch(e){text('msg',e.message);}}
async function swap(yes){try{drawRemote(await api('/api/swap?yes='+yes));}catch(e){text('msg',e.message);}}
async function swapChoose(n){try{drawRemote(await api('/api/swapchoose?n='+n));}catch(e){text('msg',e.message);}}
async function finalReveal(){try{drawRemote(await api('/api/final'));}catch(e){text('msg',e.message);}}
function startPlay(){async function tick(){try{drawRemote(await api('/api/state'));}catch(e){}setTimeout(tick,1200);}tick();}
function startTV(){async function tick(){try{drawTV(await api('/api/state'));}catch(e){text('msg','In attesa del telefono...');}setTimeout(tick,1200);}tick();}
