// Shared helpers for all MEEL concepts
(function(){
  const D = window.MEEL;
  const $ = (s, r=document) => r.querySelector(s);
  const $$ = (s, r=document) => [...r.querySelectorAll(s)];
  const esc = s => String(s).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
  const byCat = c => D.items.filter(i => i.cat === c);
  const find = id => D.items.find(i => i.id === id);
  const pick = ids => ids.map(find);
  // reveal-on-scroll
  function reveal(sel='.rv'){
    const io = new IntersectionObserver(es => es.forEach(e => { if(e.isIntersecting){ e.target.classList.add('in'); io.unobserve(e.target);} }), {threshold:.12});
    $$(sel).forEach(el => io.observe(el));
  }
  // remove intro after its last animation
  function endIntro(gate, ms, opts={}){
    const hold = new URLSearchParams(location.search).get('hold');
    if(hold !== null){ // preview helper: freeze intro at a given ms
      requestAnimationFrame(() => requestAnimationFrame(() => document.getAnimations().forEach(a => { a.pause(); a.currentTime = +hold; })));
      return;
    }
    if(new URLSearchParams(location.search).has('skip')){ gate.remove(); document.body.classList.add('opened'); return; }
    const done = () => { if(!gate.isConnected) return; gate.remove(); document.body.classList.add('opened'); };
    setTimeout(done, ms);
    if(!opts.noClick) gate.addEventListener('click', () => { gate.classList.add('skip'); setTimeout(done, 350); });
  }
  window.M = { D, $, $$, esc, byCat, find, pick, reveal, endIntro };
})();
