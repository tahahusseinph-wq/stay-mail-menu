/* MEEL brewing stage: draws a glass and plays each preparation step on a canvas.
   Brew.mount(canvas, item, {onStep, onIng, onDone}) -> controller {play, pause, restart, go(step), destroy} */
(function(){
const GOLD='#b68a4a', INK='#2b2118';
const hex=h=>{h=h.replace('#','');if(h.length===3)h=h.split('').map(x=>x+x).join('');return [parseInt(h.slice(0,2),16),parseInt(h.slice(2,4),16),parseInt(h.slice(4,6),16)]};
const rgb=(c,a=1)=>`rgba(${c[0]|0},${c[1]|0},${c[2]|0},${a})`;
const mixc=(a,b,t)=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,a[2]+(b[2]-a[2])*t];
const lighten=(c,t)=>mixc(c,[255,255,255],t), darken=(c,t)=>mixc(c,[0,0,0],t);
const ease=t=>t<.5?2*t*t:1-Math.pow(-2*t+2,2)/2, easeOut=t=>1-Math.pow(1-t,3), clamp=(v,a=0,b=1)=>Math.max(a,Math.min(b,v));
const rnd=(a,b)=>a+Math.random()*(b-a);

const DUR={mark:.05,ice:1.4,stir:1.7,soda:2.4,lid:.8,straw:.7,serve:1.6,shot:2,powder:1.3,drizzle:1.5,foam:1.1,art:1.3,steam:.05,brew:2.1,blend:2,whisk:1.8,v60:1.6,grind:1.5,machine:1.1,crema:.7,steamwand:1.5,simmer:1.7,foamup:1.5};

function mount(cv,item,cb={}){
  const ctx=cv.getContext('2d');
  const W=300,Hh=380; let dpr=Math.min(2.5,window.devicePixelRatio||1);
  function size(){const r=cv.getBoundingClientRect();const s=r.width/W;cv.width=Math.round(W*s*dpr);cv.height=Math.round(Hh*s*dpr);ctx.setTransform(s*dpr,0,0,s*dpr,0,0)}
  size();
  const hot=item.cup==='hot';
  const G=hot?{cx:150,bot:345,h:165,wt:146,wb:106}:{cx:150,bot:350,h:215,wt:144,wb:102};
  G.top=G.bot-G.h;
  const FIN=hex(item.fin||'#c9a15f');
  const img=new Image();img.src=item.img;
  // ---------- state ----------
  let S;
  function reset(){S={layers:[],ice:[],bub:[],fizz:0,stream:null,vessel:null,label:null,spoon:null,lidA:0,lidY:-60,strawA:0,strawY:-120,
    steam:0,drz:[],drzTop:[],foam:0,foamC:[251,244,230],art:0,crema:0,photo:0,wave:0,side:null,cone:null,dust:[],drops:[],t:0,glow:0}}
  // ---------- geometry ----------
  const wAt=y=>G.wb+(G.wt-G.wb)*((G.bot-y)/G.h);
  const lvl=()=>S.layers.reduce((s,l)=>s+l.h,0);
  const yOf=f=>G.bot-6-f*(G.h-14);
  function cupPath(inset=0){const b=G.bot-inset,t=G.top+inset;ctx.beginPath();ctx.moveTo(G.cx-G.wt/2+inset,t);ctx.lineTo(G.cx-G.wb/2+inset,b-8);ctx.quadraticCurveTo(G.cx-G.wb/2+inset,b,G.cx-G.wb/2+8+inset,b);ctx.lineTo(G.cx+G.wb/2-8-inset,b);ctx.quadraticCurveTo(G.cx+G.wb/2-inset,b,G.cx+G.wb/2-inset,b-8);ctx.lineTo(G.cx+G.wt/2-inset,t);ctx.closePath()}
  // ---------- tasks ----------
  const tasks=[]; // {step,a,dur,start}
  item.anim.forEach((acts,si)=>acts.forEach(a=>{let d=DUR[a.a]||1.4;if(a.a==='pour')d=(1.1+a.amt*2.6)*(a.slow?1.5:1)+.5;tasks.push({si,a,dur:d})}));
  let T=0;tasks.forEach(k=>{k.start=T;T+=k.dur+.12});const TOTAL=T;
  const stepStart=si=>{const k=tasks.find(x=>x.si===si);return k?k.start:0};

  // vessel pour helper: returns spout point
  function vesselAt(v,p){ // p 0..1 lifecycle: in(0-.18) pour(.18-.82) out(.82-1)
    const inn=easeOut(clamp(p/.18)),out=ease(clamp((p-.82)/.18));
    const tilt=v==='spoon'?0:(-1.9*clamp((p-.1)/.15)*(1-clamp((p-.8)/.12)));
    return {x:G.cx+62+(1-inn)*90+out*90,y:G.top-62,ang:tilt,alpha:Math.min(inn,1-out)}
  }
  const pouring=p=>p>.24&&p<.8;

  function addLiquid(c,dh,mode){
    const L=S.layers;
    if(mode==='layer'||mode==='top'||mode==='sink'||!L.length){
      const last=L[L.length-1];
      if(last&&last.tag===mode+c.join()) last.h+=dh; else L.push({c:c.slice(),h:dh,tag:mode+c.join(),soft:mode==='top'||mode==='sink'?16:4});
      if(mode==='sink'&&L.length>1){const b=L[L.length-2];b.c=mixc(b.c,c,.006)}
    }else{ // mix into top layer
      const l=L[L.length-1];const w=dh/(l.h+dh);l.c=mixc(l.c,mode==='under'?[204,156,108]:c,Math.min(1,w*1.2));l.h+=dh;
    }
  }
  function used(k){cb.onIng&&cb.onIng(k)}
  let _lastLbl='';const _lbl=()=>{const l=S.label&&S.label.t;if(l&&l!==_lastLbl){_lastLbl=l;cb.onLabel&&cb.onLabel(l)}};

  const RUN={
    ice(k,p,dt,first){if(first){const n=k.a.crushed?26:6;for(let i=0;i<n;i++){const s=k.a.crushed?rnd(9,13):rnd(30,36);S.ice.push({x:G.cx+rnd(-G.wb/2+s/2+6,G.wb/2-s/2-6)*.9,y:G.top-80-i*(k.a.crushed?6:22),vy:0,s,rot:rnd(-.5,.5),vr:rnd(-2,2),row:k.a.crushed?Math.floor(i/6):Math.floor(i/3),delay:i*(k.a.crushed?.02:.12)})}used('تلج')}},
    pour(k,p,dt,first){const a=k.a;if(first){used(a.ing);S.label={t:a.label||a.ing,c:hex(a.c),a:0};S._pc=hex(a.c)}
      const v=vesselAt(a.v,p);S.vessel={type:a.v,c:hex(a.c),...v};S.label.a=v.alpha;S.label.x=v.x;S.label.y=v.y-52;
      if(pouring(p)){const q=(clamp((p-.24)/.56));const rate=a.amt/.56;addLiquid(hex(a.c),rate*dt/k.dur,a.mode);S.wave=Math.min(1,S.wave+dt*3);
        const sp=spout(a.v,v);S.stream={x0:sp.x,y0:sp.y,c:hex(a.c),w:a.slow?3:(a.v==='jug'||a.v==='pitcher'||a.v==='teapot'||a.v==='blender'?7:5),a:1,spoon:a.v==='spoon'}}
      else S.stream=null},
    soda(k,p,dt,first){if(first){used('صودا');S.label={t:'صودا',c:[200,225,235],a:0}}
      const v=vesselAt('can',p);S.vessel={type:'can',c:[215,232,240],...v};S.label.a=v.alpha;S.label.x=v.x;S.label.y=v.y-52;
      if(pouring(p)){addLiquid([236,246,250],k.a.amt*dt/(k.dur*.56),k.a.mode==='layer'?'layer':'mix');const top=S.layers[S.layers.length-1];top.c=mixc(top.c,k.a.to?hex(k.a.to):FIN,dt*1.4);S.fizz=1;S.wave=1;const sp=spout('can',v);S.stream={x0:sp.x,y0:sp.y,c:[225,240,246],w:6,a:.8}}else S.stream=null},
    stir(k,p,dt,first){if(first)S._stirFrom=S.layers.map(l=>l.c.slice());S.spoon={p,ang:p*Math.PI*6};const to=k.a.to?hex(k.a.to):FIN;const e=ease(p);
      if(S.layers.length){S.layers.forEach((l,i)=>l.c=mixc(S._stirFrom[i],to,e));if(p>.92&&S.layers.length>1){const h=lvl();S.layers=[{c:to.slice(),h,tag:'mix',soft:4}]}}
      S.wave=Math.max(S.wave,.6);if(p>.98)S.spoon=null},
    shot(k,p,dt,first){if(first){used(k.a.ing.includes('مزدوج')?'مزدوج':'إسبريسو');S.label={t:k.a.ing,c:[58,34,19],a:0}}
      const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);S.side={type:'machine',a:Math.min(inn,1-out),y:G.top-70-(1-inn)*40};S.label.a=S.side.a;S.label.x=G.cx;S.label.y=G.top-118;
      if(p>.2&&p<.85){addLiquid([58,34,19],k.a.amt*dt/(k.dur*.65),k.a.mode==='sink'?'sink':k.a.mode==='top'?'top':'layer');S.stream={x0:G.cx,y0:G.top-48,c:[70,40,22],w:3,a:1,twin:true}}else S.stream=null},
    powder(k,p,dt,first){if(first){used(k.a.ing);S.label={t:k.a.ing,c:hex(k.a.c),a:0}}const inn=easeOut(clamp(p/.2)),out=clamp((p-.8)/.2);
      S.side={type:'scoop',c:hex(k.a.c),a:Math.min(inn,1-out),x:G.cx+30,y:G.top-60,tilt:clamp((p-.2)/.2)};S.label.a=S.side.a;S.label.x=G.cx+30;S.label.y=G.top-104;
      if(p>.3&&p<.7)for(let i=0;i<3;i++)S.dust.push({x:G.cx+rnd(8,34),y:G.top-50,vy:rnd(40,90),c:hex(k.a.c),s:rnd(1.5,3)});
      if(p>.35&&p<.75)addLiquid(hex(k.a.c),k.a.amt*dt/(k.dur*.4),'mix')},
    drizzle(k,p,dt,first){if(first){used(k.a.ing);S.label={t:k.a.ing,c:hex(k.a.c),a:0};S._drzN=0}
      const v=vesselAt('sauce',p);S.vessel={type:'sauce',c:hex(k.a.c),...v,ang:-2.4*clamp((p-.1)/.15)*(1-clamp((p-.8)/.12))};S.label.a=v.alpha;S.label.x=v.x;S.label.y=v.y-52;
      if(pouring(p)){const q=(p-.24)/.56;if(k.a.where==='walls'){while(S._drzN<q*8){const i=S._drzN++;S.drz.push({x:(i%2?-1:1)*(G.wt/2-14-((i/2)|0)*3),c:hex(k.a.c),len:0,ph:rnd(0,6)})}}
        else{S.drzTop.push({x:G.cx+Math.sin(q*30)*G.wt*.32,c:hex(k.a.c)})}}
      S.drz.forEach(d=>d.len=Math.min(1,d.len+dt*.9))},
    foam(k,p,dt,first){if(first){used(k.a.ing==='رغوة'?'رغوة':k.a.ing);S.foamC=hex(k.a.c)}S.foam=ease(p)},
    art(k,p){S.art=ease(p)},
    steam(){S.steam=1},
    crema(k,p){S.crema=ease(p)},
    lid(k,p,dt,first){if(first)S.fizz=Math.min(S.fizz,.6);const e=easeOut(p);S.lidA=e;S.lidY=-60*(1-e)},
    straw(k,p){const e=easeOut(p);S.strawA=1;S.strawY=-120*(1-e)},
    serve(k,p,dt,first){if(first){S.vessel=null;S.stream=null;S.label=null;S.side=null}S.photo=ease(clamp((p-.15)/.85));S.glow=Math.sin(p*Math.PI)},
    brew(k,p,dt,first){if(first){if(k.a.ing)used(k.a.ing);S.label={t:k.a.label,c:hex(k.a.c),a:0}}const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);
      const kind=/عربي|دلّة/.test(k.a.label)?'dallah':/تركي/.test(k.a.label)?'cezve':'pot';if(first)S._potC=hex(k.a.c);
      S.side={type:kind,c:hex(k.a.c),a:Math.min(inn,1-out),x:78,y:G.top-30,boil:p};S.label.a=S.side.a;S.label.x=78;S.label.y=G.top-128},
    mark(k,p,dt,first){if(first)(k.a.ings||[]).forEach(used)},
    simmer(k,p,dt,first){if(first){S.label={t:k.a.label||'شاي كرك',c:hex(k.a.to),a:0};(k.a.ings||[]).forEach(used);S._potFrom=S._potC||hex('#b4621c')}const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);
      S._potC=mixc(S._potFrom,hex(k.a.to),ease(p));S.side={type:'pot',c:S._potC,a:Math.min(inn,1-out),x:78,y:G.top-30,boil:p};S.label.a=S.side.a;S.label.x=78;S.label.y=G.top-128},
    foamup(k,p){const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);S.side={type:'cezve',c:hex(k.a.c),a:Math.min(inn,1-out),x:78,y:G.top-30,boil:p,foam:p};S.label={t:'قهوة تركية',c:hex(k.a.c),a:S.side.a,x:78,y:G.top-128}},
    blend(k,p,dt,first){if(first){used(k.a.ing||'');S.label={t:k.a.label,c:hex(k.a.c),a:0}}const inn=easeOut(clamp(p/.15)),out=clamp((p-.88)/.12);
      S.side={type:'blender',c:hex(k.a.c),a:Math.min(inn,1-out),x:74,y:G.top-20,shake:p>.2&&p<.85};S.label.a=S.side.a;S.label.x=86;S.label.y=G.top-140},
    whisk(k,p,dt,first){if(first){used(k.a.ing);S.label={t:'ماتشا',c:hex(k.a.c),a:0}}const inn=easeOut(clamp(p/.15)),out=clamp((p-.88)/.12);
      S.side={type:'bowl',c:hex(k.a.c),a:Math.min(inn,1-out),x:78,y:G.top-26,spin:p};S.label.a=S.side.a;S.label.x=78;S.label.y=G.top-112},
    grind(k,p,dt,first){if(first){used('بن');S.label={t:'بن',c:[90,55,30],a:0}}const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);
      S.side={type:'grinder',a:Math.min(inn,1-out),x:78,y:G.top-20,spin:p};S.label.a=S.side.a;S.label.x=78;S.label.y=G.top-132},
    machine(k,p){const inn=easeOut(clamp(p/.4));S.side={type:'machine',a:inn,y:G.top-70-(1-inn)*40};S.label={t:'إسبريسو',c:[58,34,19],a:inn,x:G.cx,y:G.top-118}},
    steamwand(k,p,dt,first){if(first){used('حليب');S.label={t:'حليب',c:[246,237,224],a:0}}const inn=easeOut(clamp(p/.15)),out=clamp((p-.85)/.15);
      S.side={type:'pitcherSteam',a:Math.min(inn,1-out),x:78,y:G.top-24,boil:p};S.label.a=S.side.a;S.label.x=78;S.label.y=G.top-130},
    v60(k,p,dt,first){const st=k.a.stage;S.cone=S.cone||{a:0,coffee:0,water:0};
      if(first){S.label={t:{filter:'V60',coffee:'بن مختص',bloom:'مي',drip:'مي'}[st],c:[120,80,45],a:1,x:G.cx,y:G.top-120};if(st==='coffee')used('بن');if(st==='bloom'||st==='drip')used('مي')}
      if(st==='filter')S.cone.a=easeOut(p);if(st==='coffee')S.cone.coffee=easeOut(p);
      if(st==='bloom'||st==='drip'){const v=vesselAt('kettle',Math.min(p*1.1,1));S.vessel={type:'kettle',c:[230,240,245],...v,x:v.x+10,y:v.y-30};S.cone.water=st==='bloom'?.4:.9;
        if(pouring(p)){const sp=spout('kettle',S.vessel);S.stream={x0:sp.x,y0:sp.y,c:[225,238,244],w:3,a:.9,to:{x:G.cx,y:G.top-56}}}else S.stream=null;
        if(st==='drip'&&p>.2){if(Math.random()<.5)S.drops.push({x:G.cx+rnd(-2,2),y:G.top-24,vy:60});addLiquid([138,74,32],k.a.amt*dt/(k.dur*.8),'mix')}}
      if(st==='drip'&&p>.97)S.cone.out=1;S.label.a=1-clamp((p-.85)/.15)},
  };

  function spout(type,v){const L={bottle:[0,-40],jug:[-18,-26],pitcher:[-20,-26],can:[-8,-30],teapot:[-30,-14],kettle:[-30,-14],dallah:[-30,-30],cezve:[-26,-10],spoon:[-26,0],cup:[-20,-8],blender:[-16,-46],sauce:[0,-40]}[type]||[0,-30];
    const c=Math.cos(v.ang),s=Math.sin(v.ang);return {x:v.x+L[0]*c-L[1]*s,y:v.y+L[0]*s+L[1]*c}}

  // ---------- physics that run every frame ----------
  function physics(dt){
    const lv=yOf(lvl());
    S.ice.forEach(c=>{if(c.delay>0){c.delay-=dt;return}c.vy+=900*dt;c.y+=c.vy*dt;c.rot+=c.vr*dt;
      const rest=G.bot-8-c.s/2-c.row*c.s*.78;const flo=lvl()>0.05?lv+c.s*.42+c.row*c.s*.62:9999;const tgt=Math.min(rest,flo);
      if(c.y>tgt){c.y=tgt;c.vy=-c.vy*.25;c.vr*=.6;if(Math.abs(c.vy)<20)c.vy=0}
      const half=wAt(c.y)/2-c.s/2-4;c.x=clamp(c.x,G.cx-half,G.cx+half)});
    if(S.fizz>0&&lvl()>.05){for(let i=0;i<3;i++)if(Math.random()<.6)S.bub.push({x:G.cx+rnd(-1,1)*(G.wb/2-8),y:G.bot-10,r:rnd(1,2.6),vy:rnd(40,90)})}
    S.bub.forEach(b=>{b.y-=b.vy*dt;b.x+=Math.sin(b.y*.1)*.2});S.bub=S.bub.filter(b=>b.y>lv+2).slice(-140);
    S.dust.forEach(d=>{d.y+=d.vy*dt;d.vy+=200*dt});S.dust=S.dust.filter(d=>d.y<lv);
    S.drops.forEach(d=>{d.y+=d.vy*dt;d.vy+=500*dt});S.drops=S.drops.filter(d=>d.y<lv);
    S.wave=Math.max(0,S.wave-dt*.9);S.fizz=Math.max(0,S.fizz-dt*.05);
  }

  // ---------- drawing ----------
  function drawLiquid(time){
    const L=S.layers;if(!L.length)return;
    ctx.save();cupPath(3);ctx.clip();
    let acc=0;const topY=yOf(lvl());
    L.forEach((l,i)=>{const y0=yOf(acc),y1=yOf(acc+l.h);acc+=l.h;
      const g=ctx.createLinearGradient(0,y1-l.soft,0,y0);g.addColorStop(0,rgb(l.c,i===L.length-1?1:1));g.addColorStop(1,rgb(l.c));
      ctx.fillStyle=rgb(l.c);ctx.fillRect(G.cx-G.wt,y1,G.wt*2,y0-y1+1);
      if(i>0&&l.soft>4){const pg=ctx.createLinearGradient(0,y0-l.soft,0,y0+l.soft);pg.addColorStop(0,rgb(l.c,1));pg.addColorStop(1,rgb(l.c,0));ctx.fillStyle=pg;ctx.fillRect(G.cx-G.wt,y0-l.soft,G.wt*2,l.soft*2)}});
    // shading for roundness
    const sg=ctx.createLinearGradient(G.cx-G.wt/2,0,G.cx+G.wt/2,0);sg.addColorStop(0,'rgba(0,0,0,.16)');sg.addColorStop(.25,'rgba(255,255,255,.06)');sg.addColorStop(.6,'rgba(255,255,255,0)');sg.addColorStop(1,'rgba(0,0,0,.14)');
    ctx.fillStyle=sg;ctx.fillRect(G.cx-G.wt,topY,G.wt*2,G.bot-topY);
    // foam / crema
    if(S.foam>0){ctx.fillStyle=rgb(S.foamC);ctx.fillRect(G.cx-G.wt,topY,G.wt*2,22*S.foam);const fg=ctx.createLinearGradient(0,topY+22*S.foam-6,0,topY+22*S.foam+6);fg.addColorStop(0,rgb(S.foamC));fg.addColorStop(1,rgb(S.foamC,0));ctx.fillStyle=fg;ctx.fillRect(G.cx-G.wt,topY+22*S.foam-6,G.wt*2,12)}
    if(S.crema>0){ctx.fillStyle=rgb([185,129,74],S.crema);ctx.fillRect(G.cx-G.wt,topY,G.wt*2,7)}
    // bubbles
    S.bub.forEach(b=>{ctx.strokeStyle='rgba(255,255,255,.75)';ctx.lineWidth=.8;ctx.beginPath();ctx.arc(b.x,b.y,b.r,0,7);ctx.stroke()});
    // wall drizzle
    S.drz.forEach(d=>{ctx.strokeStyle=rgb(d.c,.85);ctx.lineWidth=3;ctx.lineCap='round';ctx.beginPath();const y0=G.top+16,y1=y0+(G.h-40)*d.len;for(let y=y0;y<=y1;y+=4){const x=G.cx+d.x*(wAt(y)/G.wt)+Math.sin(y*.06+d.ph)*3;y===y0?ctx.moveTo(x,y):ctx.lineTo(x,y)}ctx.stroke()});
    ctx.restore();
    // surface ellipse
    const w=wAt(topY)/2-3,amp=1.2+S.wave*3;
    ctx.save();ctx.beginPath();for(let x=-w;x<=w;x+=3){const y=topY+Math.sin(x*.12+time*6)*amp*(1-Math.abs(x)/w*.5);x===-w?ctx.moveTo(G.cx+x,y):ctx.lineTo(G.cx+x,y)}
    ctx.ellipse(G.cx,topY,w,6,0,0,Math.PI,false);ctx.closePath();
    const top=S.art>0?mixc(S.foamC,[196,146,98],S.art):S.foam>0?S.foamC:S.crema>.3?[185,129,74]:lighten(L[L.length-1].c,.18);ctx.fillStyle=rgb(top);ctx.fill();
    if(S.drzTop.length){ctx.clip();ctx.strokeStyle=rgb(S.drzTop[0].c);ctx.lineWidth=2.2;ctx.beginPath();S.drzTop.forEach((d,i)=>{const y=topY+Math.sin(i*.9)*4;i?ctx.lineTo(d.x,y):ctx.moveTo(d.x,y)});ctx.stroke()}
    if(S.art>0){ctx.globalAlpha=S.art;ctx.fillStyle='#fffaf0';ctx.save();ctx.translate(G.cx,topY);ctx.scale(1,.42);heart(0,0,34*S.art);ctx.restore();ctx.globalAlpha=1}
    ctx.restore();
  }
  function heart(x,y,s){ctx.beginPath();ctx.moveTo(x,y+s*.35);ctx.bezierCurveTo(x-s*1.4,y-s*.4,x-s*.6,y-s*1.1,x,y-s*.45);ctx.bezierCurveTo(x+s*.6,y-s*1.1,x+s*1.4,y-s*.4,x,y+s*.35);ctx.fill()}
  function drawIce(){ctx.save();cupPath(3);ctx.clip();S.ice.forEach(c=>{if(c.delay>0)return;ctx.save();ctx.translate(c.x,c.y);ctx.rotate(c.rot);const s=c.s;
      ctx.fillStyle='rgba(235,247,252,.45)';ctx.strokeStyle='rgba(255,255,255,.9)';ctx.lineWidth=1.2;rr(-s/2,-s/2,s,s,s*.22);ctx.fill();ctx.stroke();
      ctx.fillStyle='rgba(255,255,255,.55)';rr(-s/2+3,-s/2+3,s*.35,s*.18,2);ctx.fill();ctx.restore()});ctx.restore();
    // cubes still above the cup while falling
    S.ice.forEach(c=>{if(c.delay>0||c.y>G.top)return;ctx.save();ctx.translate(c.x,c.y);ctx.rotate(c.rot);ctx.fillStyle='rgba(235,247,252,.7)';ctx.strokeStyle='#fff';rr(-c.s/2,-c.s/2,c.s,c.s,c.s*.22);ctx.fill();ctx.stroke();ctx.restore()})}
  function rr(x,y,w,h,r){ctx.beginPath();ctx.moveTo(x+r,y);ctx.arcTo(x+w,y,x+w,y+h,r);ctx.arcTo(x+w,y+h,x,y+h,r);ctx.arcTo(x,y+h,x,y,r);ctx.arcTo(x,y,x+w,y,r);ctx.closePath()}
  function drawGlassBack(){ctx.save();cupPath();ctx.fillStyle='rgba(255,255,255,.35)';ctx.fill();ctx.restore();
    // shadow
    const sh=ctx.createRadialGradient(G.cx,G.bot+4,4,G.cx,G.bot+4,G.wb*.8);sh.addColorStop(0,'rgba(90,58,34,.25)');sh.addColorStop(1,'rgba(90,58,34,0)');ctx.fillStyle=sh;ctx.fillRect(G.cx-G.wb,G.bot-10,G.wb*2,24)}
  function drawGlassFront(){ctx.save();const A=ctx.globalAlpha;cupPath();ctx.strokeStyle='rgba(120,100,80,.45)';ctx.lineWidth=1.6;ctx.stroke();
    // highlights
    ctx.strokeStyle='rgba(255,255,255,.8)';ctx.lineWidth=4;ctx.lineCap='round';ctx.beginPath();ctx.moveTo(G.cx-G.wt/2+14,G.top+16);ctx.lineTo(G.cx-G.wb/2+12,G.bot-30);ctx.stroke();
    ctx.lineWidth=2;ctx.globalAlpha=A*.6;ctx.beginPath();ctx.moveTo(G.cx+G.wt/2-16,G.top+22);ctx.lineTo(G.cx+G.wb/2-14,G.top+70);ctx.stroke();ctx.globalAlpha=A;
    // rim
    ctx.strokeStyle='rgba(120,100,80,.5)';ctx.lineWidth=1.4;ctx.beginPath();ctx.ellipse(G.cx,G.top,G.wt/2,6,0,0,Math.PI*2);ctx.stroke();
    if(!hot){ctx.globalAlpha=A*.55;ctx.drawImage(LOGO,G.cx-17,G.top+G.h*.34,34,42);ctx.globalAlpha=A}
    else{ctx.strokeStyle='rgba(120,100,80,.45)';ctx.lineWidth=7;ctx.beginPath();ctx.arc(G.cx+G.wt/2-2,G.top+G.h*.42,28,-1.2,1.2);ctx.stroke()}
    ctx.restore()}
  function drawLidStraw(){if(S.strawA){ctx.save();ctx.translate(0,S.strawY);ctx.strokeStyle='#c99a3e';ctx.lineWidth=7;ctx.lineCap='round';ctx.beginPath();ctx.moveTo(G.cx+8,G.bot-40);ctx.lineTo(G.cx+34,G.top-92);ctx.stroke();ctx.strokeStyle='rgba(255,240,200,.7)';ctx.lineWidth=2;ctx.beginPath();ctx.moveTo(G.cx+10,G.top+40);ctx.lineTo(G.cx+32,G.top-88);ctx.stroke();ctx.restore()}
    if(S.lidA>0){ctx.save();ctx.globalAlpha=S.lidA;ctx.translate(0,S.lidY);ctx.fillStyle='rgba(255,255,255,.28)';ctx.strokeStyle='rgba(120,100,80,.5)';ctx.lineWidth=1.4;
      ctx.beginPath();ctx.ellipse(G.cx,G.top-2,G.wt/2+5,8,0,0,Math.PI*2);ctx.fill();ctx.stroke();
      ctx.beginPath();ctx.moveTo(G.cx-G.wt/2+4,G.top-4);ctx.bezierCurveTo(G.cx-G.wt/2+4,G.top-70,G.cx+G.wt/2-4,G.top-70,G.cx+G.wt/2-4,G.top-4);ctx.fill();ctx.stroke();
      ctx.strokeStyle='rgba(255,255,255,.85)';ctx.lineWidth=3;ctx.beginPath();ctx.arc(G.cx-18,G.top-22,26,3.6,4.4);ctx.stroke();ctx.restore()}}
  function drawStream(time){const s=S.stream;if(!s)return;const tx=s.to?s.to.x:G.cx+6,ty=s.to?s.to.y:yOf(lvl())-2;ctx.save();ctx.strokeStyle=rgb(s.c,s.a);ctx.lineCap='round';
    const one=(x0,w)=>{ctx.lineWidth=w;ctx.beginPath();ctx.moveTo(x0,s.y0);ctx.quadraticCurveTo(x0+(tx-x0)*.15,s.y0+40,tx+Math.sin(time*20)*1.2+(x0-s.x0),ty);ctx.stroke()};
    if(s.twin){one(s.x0-5,2.4);one(s.x0+5,2.4)}else one(s.x0,s.w);
    ctx.fillStyle=rgb(lighten(s.c,.3),.6);ctx.beginPath();ctx.ellipse(tx,ty,10,3,0,0,7);ctx.fill();ctx.restore()}
  function drawVessel(){const v=S.vessel;if(!v||v.alpha<=0)return;ctx.save();ctx.globalAlpha=v.alpha;ctx.translate(v.x,v.y);ctx.rotate(v.ang);ctx.lineWidth=1.6;ctx.strokeStyle=GOLD;ctx.lineJoin='round';
    const fillC=rgb(v.c,.9);
    switch(v.type){
      case 'bottle':case 'sauce':rr(-14,-26,28,52,7);ctx.fillStyle='rgba(255,255,255,.85)';ctx.fill();ctx.stroke();ctx.fillStyle=fillC;rr(-11,-8,22,31,5);ctx.fill();ctx.fillStyle=GOLD;rr(-6,-40,12,14,3);ctx.fill();if(v.type==='bottle'){ctx.fillStyle='#fff';ctx.fillRect(-11,2,22,9);ctx.fillStyle=GOLD;ctx.font='bold 7px sans-serif';ctx.textAlign='center';ctx.fillText('MEEL',0,9)}break;
      case 'jug':case 'pitcher':ctx.beginPath();ctx.moveTo(-16,-24);ctx.lineTo(-22,-28);ctx.lineTo(-14,-18);ctx.lineTo(-16,24);ctx.lineTo(16,24);ctx.lineTo(18,-24);ctx.closePath();ctx.fillStyle=v.type==='pitcher'?'#dcdcd8':'rgba(255,255,255,.9)';ctx.fill();ctx.stroke();ctx.fillStyle=fillC;ctx.fillRect(-14,-6,30,28);ctx.beginPath();ctx.arc(22,0,10,-1.4,1.4);ctx.stroke();break;
      case 'can':rr(-13,-28,26,56,5);ctx.fillStyle='#e9eef0';ctx.fill();ctx.stroke();ctx.fillStyle='#7cc4d8';ctx.fillRect(-13,-6,26,16);ctx.fillStyle='#fff';ctx.font='bold 7px sans-serif';ctx.textAlign='center';ctx.fillText('SODA',0,5);break;
      case 'teapot':case 'kettle':ctx.beginPath();ctx.ellipse(0,4,24,20,0,0,7);ctx.fillStyle=v.type==='kettle'?'#e8e2d6':'#f3ede2';ctx.fill();ctx.stroke();ctx.beginPath();ctx.moveTo(-20,-2);ctx.lineTo(-34,-14);ctx.stroke();ctx.beginPath();ctx.arc(22,4,10,-1.2,1.2);ctx.stroke();ctx.fillStyle=GOLD;rr(-5,-20,10,6,2);ctx.fill();ctx.fillStyle=fillC;ctx.beginPath();ctx.ellipse(0,10,18,8,0,0,7);ctx.fill();break;
      case 'dallah':ctx.beginPath();ctx.moveTo(-14,22);ctx.quadraticCurveTo(-22,4,-10,-6);ctx.lineTo(-8,-22);ctx.quadraticCurveTo(0,-32,8,-22);ctx.lineTo(10,-6);ctx.quadraticCurveTo(22,4,14,22);ctx.closePath();ctx.fillStyle='#e9c46a';ctx.fill();ctx.stroke();ctx.beginPath();ctx.moveTo(-9,-12);ctx.quadraticCurveTo(-28,-24,-34,-30);ctx.stroke();ctx.beginPath();ctx.arc(16,4,9,-1.3,1.3);ctx.stroke();break;
      case 'cezve':rr(-14,-10,28,30,6);ctx.fillStyle='#c98b4a';ctx.fill();ctx.stroke();ctx.beginPath();ctx.moveTo(14,0);ctx.lineTo(40,-6);ctx.lineWidth=4;ctx.stroke();break;
      case 'spoon':ctx.lineWidth=3;ctx.beginPath();ctx.moveTo(-30,0);ctx.lineTo(30,-30);ctx.stroke();ctx.fillStyle=fillC;ctx.beginPath();ctx.ellipse(-30,0,9,5,-.4,0,7);ctx.fill();ctx.stroke();break;
      case 'cup':ctx.beginPath();ctx.moveTo(-20,-10);ctx.quadraticCurveTo(-18,18,0,18);ctx.quadraticCurveTo(18,18,20,-10);ctx.closePath();ctx.fillStyle='#f5efe3';ctx.fill();ctx.stroke();ctx.fillStyle=fillC;ctx.beginPath();ctx.ellipse(0,-8,18,5,0,0,7);ctx.fill();break;
      case 'blender':rr(-16,-46,32,58,6);ctx.fillStyle='rgba(255,255,255,.85)';ctx.fill();ctx.stroke();ctx.fillStyle=fillC;rr(-13,-26,26,36,5);ctx.fill();ctx.fillStyle='#8a7865';rr(-18,12,36,14,4);ctx.fill();break;
    }
    ctx.restore()}
  function drawSide(time){const s=S.side;if(!s||s.a<=0)return;ctx.save();ctx.globalAlpha=s.a;ctx.strokeStyle=GOLD;ctx.lineWidth=1.6;const c=s.c?rgb(s.c):'#ccc';
    if(s.type==='machine'){ctx.translate(G.cx,s.y);ctx.fillStyle='#3f3a36';rr(-60,-60,120,46,8);ctx.fill();ctx.fillStyle='#b9b4ad';rr(-24,-16,48,12,4);ctx.fill();ctx.fillStyle='#2b2118';rr(-10,-6,20,8,3);ctx.fill();ctx.fillStyle='#c9a15f';ctx.font='bold 10px sans-serif';ctx.textAlign='center';ctx.fillText('MEEL',0,-34)}
    else if(s.type==='scoop'){ctx.translate(s.x,s.y);ctx.rotate(-.2-s.tilt*1.2);ctx.lineWidth=3;ctx.beginPath();ctx.moveTo(0,0);ctx.lineTo(40,-6);ctx.stroke();ctx.fillStyle=c;ctx.beginPath();ctx.ellipse(-4,0,12,7,0,0,7);ctx.fill();ctx.lineWidth=1.4;ctx.stroke()}
    else{ctx.translate(s.x,s.y-34);ctx.scale(1.25,1.25);const shake=s.shake?Math.sin(time*60)*2:0;ctx.translate(shake,0);
      if(s.type==='pot'||s.type==='dallah'||s.type==='cezve'||s.type==='pitcherSteam'){ // flame
        ctx.fillStyle='rgba(240,120,40,.8)';for(let i=-2;i<=2;i++){ctx.beginPath();ctx.ellipse(i*8,30,3,7+Math.sin(time*20+i)*2,0,0,7);ctx.fill()}}
      if(s.type==='pot'){rr(-30,-14,60,40,8);ctx.fillStyle='#e8e2d6';ctx.fill();ctx.stroke();ctx.fillStyle=c;rr(-26,-6,52,28,6);ctx.fill()}
      if(s.type==='dallah'){ctx.beginPath();ctx.moveTo(-16,26);ctx.quadraticCurveTo(-24,6,-11,-4);ctx.lineTo(-9,-20);ctx.quadraticCurveTo(0,-30,9,-20);ctx.lineTo(11,-4);ctx.quadraticCurveTo(24,6,16,26);ctx.closePath();ctx.fillStyle='#e9c46a';ctx.fill();ctx.stroke();ctx.beginPath();ctx.moveTo(-10,-10);ctx.quadraticCurveTo(-30,-22,-36,-30);ctx.stroke()}
      if(s.type==='cezve'){rr(-18,-8,36,34,6);ctx.fillStyle='#c98b4a';ctx.fill();ctx.stroke();ctx.lineWidth=4;ctx.beginPath();ctx.moveTo(18,4);ctx.lineTo(46,-4);ctx.stroke();if(s.foam){ctx.fillStyle='#8a5a33';ctx.beginPath();ctx.ellipse(0,-8-s.foam*8,18,6+s.foam*4,0,Math.PI,0);ctx.fill()}}
      if(s.type==='pitcherSteam'){rr(-16,-20,32,44,6);ctx.fillStyle='#dcdcd8';ctx.fill();ctx.stroke();ctx.lineWidth=3;ctx.beginPath();ctx.moveTo(10,-48);ctx.lineTo(4,-6);ctx.stroke()}
      if(s.type==='blender'){rr(-18,-50,36,62,6);ctx.fillStyle='rgba(255,255,255,.85)';ctx.fill();ctx.stroke();ctx.fillStyle=c;rr(-15,-40+(s.shake?Math.sin(time*40)*2:0),30,48,5);ctx.fill();ctx.fillStyle='#8a7865';rr(-22,12,44,16,4);ctx.fill()}
      if(s.type==='bowl'){ctx.beginPath();ctx.moveTo(-26,-6);ctx.quadraticCurveTo(-24,22,0,22);ctx.quadraticCurveTo(24,22,26,-6);ctx.closePath();ctx.fillStyle='#f5efe3';ctx.fill();ctx.stroke();ctx.fillStyle=c;ctx.beginPath();ctx.ellipse(0,-4,23,6,0,0,7);ctx.fill();
        ctx.save();ctx.translate(Math.sin(s.spin*40)*10,-20);ctx.rotate(Math.sin(s.spin*40)*.3);ctx.strokeStyle='#c9b48a';ctx.lineWidth=1.2;for(let i=-3;i<=3;i++){ctx.beginPath();ctx.moveTo(i*2,-20);ctx.quadraticCurveTo(i*4,0,0,12);ctx.stroke()}ctx.restore()}
      if(s.type==='grinder'){ctx.fillStyle='#3f3a36';rr(-18,-6,36,36,6);ctx.fill();ctx.beginPath();ctx.moveTo(-14,-6);ctx.lineTo(-20,-44);ctx.lineTo(20,-44);ctx.lineTo(14,-6);ctx.closePath();ctx.fillStyle='rgba(255,255,255,.8)';ctx.fill();ctx.stroke();ctx.fillStyle='#5a3218';rr(-14,-36+s.spin*20,28,28-s.spin*20,3);ctx.fill()}
      if(s.boil!==undefined&&s.type!=='grinder'){for(let i=0;i<4;i++){const y=-10-((time*30+i*14)%40);ctx.strokeStyle='rgba(180,170,160,'+(.5-(-y-10)/80)+')';ctx.beginPath();ctx.moveTo(i*6-9,y);ctx.quadraticCurveTo(i*6-4,y-6,i*6-9,y-12);ctx.stroke()}}
    }
    ctx.restore()}
  function drawCone(){const c=S.cone;if(!c||c.out)return;ctx.save();ctx.globalAlpha=c.a;ctx.translate(G.cx,G.top-20);ctx.strokeStyle=GOLD;ctx.lineWidth=1.6;ctx.beginPath();ctx.moveTo(-46,-46);ctx.lineTo(46,-46);ctx.lineTo(6,0);ctx.lineTo(-6,0);ctx.closePath();ctx.fillStyle='rgba(255,255,255,.9)';ctx.fill();ctx.stroke();
    if(c.coffee){ctx.fillStyle=rgb([92,58,30],c.coffee);ctx.beginPath();ctx.moveTo(-24*c.coffee-8,-22);ctx.lineTo(24*c.coffee+8,-22);ctx.lineTo(4,-4);ctx.lineTo(-4,-4);ctx.closePath();ctx.fill()}
    if(c.water){ctx.fillStyle='rgba(120,75,40,.55)';ctx.beginPath();ctx.ellipse(0,-28,30*c.water,5,0,0,7);ctx.fill()}
    ctx.fillStyle='#c9a15f';ctx.fillRect(-56,-4,112,5);ctx.restore();
    S.drops.forEach(d=>{ctx.fillStyle='rgba(80,45,22,.9)';ctx.beginPath();ctx.ellipse(d.x,d.y,1.8,3,0,0,7);ctx.fill()})}
  function drawDust(){S.dust.forEach(d=>{ctx.fillStyle=rgb(d.c,.9);ctx.fillRect(d.x,d.y,d.s,d.s)})}
  function drawSteam(time){if(!S.steam)return;ctx.save();ctx.strokeStyle='rgba(160,140,120,.35)';ctx.lineWidth=3;ctx.lineCap='round';for(let i=0;i<3;i++){const ph=(time*.6+i*.33)%1;ctx.globalAlpha=Math.sin(ph*Math.PI)*.8;const x=G.cx-24+i*24,y=G.top-8-ph*60;ctx.beginPath();ctx.moveTo(x,y+30);ctx.bezierCurveTo(x-10,y+18,x+10,y+10,x,y);ctx.stroke()}ctx.restore()}
  function drawLabel(){const l=S.label;if(!l||!l.a||l.x===undefined)return;ctx.save();ctx.globalAlpha=Math.min(1,l.a*1.4);ctx.font='600 13px Tajawal, sans-serif';ctx.direction='rtl';const w=ctx.measureText(l.t).width+30;const x=clamp(l.x,w/2+4,W-w/2-4),y=clamp(l.y,16,Hh);
    ctx.fillStyle='rgba(255,255,255,.95)';ctx.strokeStyle='rgba(182,138,74,.6)';ctx.lineWidth=1;rr(x-w/2,y-13,w,26,13);ctx.fill();ctx.stroke();ctx.fillStyle=rgb(l.c);ctx.beginPath();ctx.arc(x+w/2-12,y,5,0,7);ctx.fill();ctx.strokeStyle='rgba(0,0,0,.12)';ctx.stroke();
    ctx.fillStyle=INK;ctx.textAlign='center';ctx.textBaseline='middle';ctx.fillText(l.t,x-5,y+1);ctx.restore()}
  function drawPhoto(){if(S.photo<=0||!img.complete||!item.bw)return;const sc=(wAt(G.top+G.h*.4)*.98)/item.bw;const w=item.w*sc,h=item.h*sc;ctx.save();ctx.globalAlpha=S.photo;
    if(S.glow>0){const g=ctx.createRadialGradient(G.cx,G.bot-h/2,10,G.cx,G.bot-h/2,h*.7);g.addColorStop(0,'rgba(255,230,180,'+(.5*S.glow)+')');g.addColorStop(1,'rgba(255,230,180,0)');ctx.fillStyle=g;ctx.fillRect(0,0,W,Hh)}
    ctx.drawImage(img,G.cx-w/2,G.bot+4-h,w,h);ctx.restore()}

  const LOGO=new Image();LOGO.src='mark-gold.webp';

  function render(time){ctx.clearRect(0,0,W,Hh);const fade=1-S.photo;
    ctx.save();ctx.globalAlpha=fade;drawGlassBack();drawLiquid(time);drawIce();drawGlassFront();drawLidStraw();drawDust();ctx.restore();
    drawCone();drawSide(time);drawVessel();drawStream(time);
    if(S.spoon){ctx.save();ctx.strokeStyle='#b9b4ad';ctx.lineWidth=3;ctx.lineCap='round';const x=G.cx+Math.cos(S.spoon.ang)*G.wb*.3;ctx.beginPath();ctx.moveTo(x,G.bot-30);ctx.lineTo(x+20,G.top-70);ctx.stroke();ctx.restore()}
    drawSteam(time);drawPhoto();drawLabel()}

  // ---------- timeline ----------
  let t=0,playing=false,raf=0,last=0,curStep=-1,done=false;
  function advance(dt){const prev=t;t+=dt;tasks.forEach(k=>{const e=k.start+k.dur;if(t>=k.start&&prev<e){const p=clamp((t-k.start)/k.dur);const first=!k._started;k._started=true;RUN[k.a.a]&&RUN[k.a.a](k,p,Math.min(dt,e-Math.max(prev,k.start)),first);if(p>=1&&!k._ended){k._ended=true;if(k.a.a==='pour'||k.a.a==='soda'||k.a.a==='drizzle'){S.stream=null;S.vessel=null}}}});
    physics(dt);_lbl();const si=(tasks.filter(k=>k.start<=t).pop()||tasks[0]).si;if(si!==curStep){curStep=si;cb.onStep&&cb.onStep(si)}
    if(t>=TOTAL&&!done){done=true;playing=false;cb.onDone&&cb.onDone()}}
  function loop(now){raf=requestAnimationFrame(loop);const dt=Math.min(.05,(now-(last||now))/1000);last=now;if(playing)advance(dt);render(now/1000)}
  function restart(){reset();tasks.forEach(k=>{k._started=k._ended=false});t=0;curStep=-1;done=false;playing=true}
  function go(step){const target=stepStart(step);restart();const was=cb.onIng;cb.onIng=null;while(t<target-.001)advance(Math.min(.04,target-t));cb.onIng=was;
    // replay ingredient highlights up to here
    tasks.filter(k=>k.start<target).forEach(k=>{const a=k.a;const key=a.a==='ice'?'تلج':a.a==='soda'?'صودا':a.a==='shot'?(a.ing.includes('مزدوج')?'مزدوج':'إسبريسو'):a.ing;key&&cb.onIng&&cb.onIng(key)});playing=true}
  reset();raf=requestAnimationFrame(loop);
  const ro=new ResizeObserver(size);ro.observe(cv);
  return {play(){if(done)restart();playing=true},pause(){playing=false},toggle(){done?restart():playing=!playing;return playing},restart,go,get playing(){return playing},get level(){return lvl()},steps:item.anim.length,
    destroy(){cancelAnimationFrame(raf);ro.disconnect()},_seek(sec){restart();while(t<sec)advance(.04);playing=false;render(sec)}};
}
window.Brew={mount};
})();
