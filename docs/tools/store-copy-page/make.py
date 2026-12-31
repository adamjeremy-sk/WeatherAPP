import re,html
L=[('en','English (Canada)','en-CA','English'),('de-DE','German','de-DE','Deutsch'),('es-419','Spanish (Latin America)','es-419','Español'),('es-ES','Spanish (Spain)','es-ES','Español'),('fr-CA','French (Canada)','fr-CA','Français'),('fr-FR','French (France)','fr-FR','Français'),('id','Indonesian','id','Bahasa Indonesia'),('pt-BR','Portuguese (Brazil)','pt-BR','Português'),('ru-RU','Russian','ru-RU','Русский')]
def part(t,n): return re.search(r'^## '+n+r'[^\n]*\n(.*?)(?=^## |\Z)',t,re.S|re.M).group(1).strip()
rows=''
for f,en,code,own in L:
    t=open(f'/home/claude/weatherapp/docs/store/listing-{f}.md').read()
    p={k:part(t,n) for k,n in(('full','Full description'),('new',"What's new"),('title','Title'),('short','Short description'))}
    assert len(p['full'])<=4000 and len(p['new'])<=500 and len(p['title'])<=30 and len(p['short'])<=80,(f,{k:len(v) for k,v in p.items()})
    assert '**' not in p['full']
    e={k:html.escape(v) for k,v in p.items()};i=f.lower()
    rows+=f'''<section id="{i}" lang="en"><div class="head"><h2>{en}</h2><p>{code}</p></div>
<button class="big" data-t="{i}-full">Copy full description</button>
<div class="more"><button data-t="{i}-new">Copy what’s new</button><button data-t="{i}-short">Copy short description</button><button data-t="{i}-title">Copy title</button></div>
<details><summary>Show the text, {len(p["full"]):,} characters</summary><pre id="{i}-full" lang="{f}">{e["full"]}</pre></details>
<pre hidden id="{i}-new">{e["new"]}</pre><pre hidden id="{i}-short">{e["short"]}</pre><pre hidden id="{i}-title">{e["title"]}</pre></section>
'''
open('index.html','w').write('''<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Play Store texts 1.0.0</title>
<meta name="claude:search" content="Copy page for the Google Play listing of WeatherAPP Libre 1.0.0 in nine languages. One button per language copies the whole full description; smaller buttons copy what's new, the short description and the title. A counter shows how many descriptions are done.">
<style>
:root{color-scheme:light dark;--bg:light-dark(#e7e4df,#171513);--ink:light-dark(#111,#f2efe9);--card:light-dark(#fff,#24211e);--soft:light-dark(#5a554e,#b5aea3);--go:light-dark(#c8371e,#f0705a);--on:light-dark(#fff,#1a0d09);--done:light-dark(#111,#f2efe9);--ondone:light-dark(#fff,#171513)}
:root[data-theme=light]{color-scheme:light}:root[data-theme=dark]{color-scheme:dark}
*{box-sizing:border-box;min-width:0}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.55 "Schibsted Grotesk",system-ui,sans-serif;overflow-x:clip}
@media (prefers-reduced-motion:reduce){*{transition:none!important}}
main{max-width:1160px;margin:auto;padding:28px 16px 60px}h1{font-size:clamp(32px,6vw,48px);line-height:1.05;margin:0 0 10px}h2{font-size:22px;line-height:1.15;margin:0}
p{margin:0}.lead{max-width:62ch;margin-bottom:8px}#count{font-weight:700}
.list{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,340px),1fr));gap:14px;margin-top:22px;align-items:start}
section{background:var(--card);padding:18px}.head{display:flex;justify-content:space-between;align-items:baseline;gap:10px;margin-bottom:14px}.head p{color:var(--soft);font-size:14px;text-align:right}
button{font:inherit;min-height:44px;border:1px solid var(--soft);background:none;color:var(--ink);padding:6px 12px;cursor:pointer}
button:focus-visible,summary:focus-visible{outline:3px solid var(--go);outline-offset:2px}
.big{width:100%;min-height:58px;border:0;background:var(--go);color:var(--on);font-weight:700;font-size:18px}.big.ok{background:var(--done);color:var(--ondone)}
.more{display:flex;flex-wrap:wrap;gap:8px;margin:10px 0}.more button{font-size:14px;flex:1 1 auto}
summary{cursor:pointer;min-height:44px;display:flex;align-items:center;color:var(--soft);font-size:14px;text-decoration:underline}
pre{white-space:pre-wrap;overflow-wrap:anywhere;font:inherit;font-size:15px;margin:0;max-height:340px;overflow-y:auto;border-top:1px solid var(--soft);padding-top:12px}pre[hidden]{display:none}
</style><link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Schibsted+Grotesk:wght@400;700&display=swap"></head><body><main>
<h1>Play Store texts, 1.0.0</h1>
<p class="lead">In Play Console, pick the language, select everything in the Full description box, and paste over it. Only the full description and what’s new changed; the short description and title are the same as before.</p>
<p id="count" role="status">0 of 9 full descriptions copied</p>
<div class="list">
'''+rows+'''</div></main><script>{
const KEY='play-texts-1.0.0',bigs=[...document.querySelectorAll('.big')];let done=[];
try{done=JSON.parse(localStorage.getItem(KEY))||[]}catch(e){}
const show=()=>{for(const b of bigs)if(done.includes(b.dataset.t)){b.classList.add('ok');b.textContent='Copied. Copy again'}
document.getElementById('count').textContent=bigs.filter(b=>done.includes(b.dataset.t)).length+' of 9 full descriptions copied'};
const old=t=>{const a=document.createElement('textarea');a.value=t;a.style.cssText='position:fixed;top:0;opacity:0';document.body.append(a);a.select();let ok=false;try{ok=document.execCommand('copy')}catch(e){}a.remove();return ok};
document.addEventListener('click',async ev=>{const b=ev.target.closest('button[data-t]');if(!b)return;const p=document.getElementById(b.dataset.t),t=p.textContent;let ok=false;
try{await navigator.clipboard.writeText(t);ok=true}catch(e){ok=old(t)}
if(!ok){b.textContent='Could not copy. Select the text below';const d=p.closest('details');if(d)d.open=true;p.hidden=false;getSelection().selectAllChildren(p);return}
if(b.className.includes('big')){if(!done.includes(b.dataset.t))done.push(b.dataset.t);try{localStorage.setItem(KEY,JSON.stringify(done))}catch(e){}show()}
else{b.dataset.n??=b.textContent;b.textContent='Copied';setTimeout(()=>b.textContent=b.dataset.n,1600)}});
show()}</script></body></html>''')
