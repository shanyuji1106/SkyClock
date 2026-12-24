import {readFileSync,writeFileSync} from 'node:fs'
const source=readFileSync('app/src/main/java/com/justin/skyclock/content/Cirrus.kt','utf8')
const paths=[...source.matchAll(/"(M[^"]+)"/g)].map(m=>m[1])
const html=`<!doctype html><html lang="zh"><meta charset="utf-8"><title>天空时钟 · 云迹</title>
<style>
*{box-sizing:border-box}body{margin:0;height:100vh;display:grid;place-content:center;background:radial-gradient(ellipse farthest-side at 90% 115%,#9fd5ef,transparent),linear-gradient(145deg,#2369ac,#59a8dc);overflow:hidden}
svg{width:100vw;max-height:98vh;cursor:pointer}path{fill:none;stroke:#c9d9e7;opacity:0;stroke-width:8;stroke-linecap:round;stroke-linejoin:round;stroke-dasharray:1;stroke-dashoffset:1}
.play path{animation:write 1.42s cubic-bezier(.37,.04,.24,1) var(--offset) both}
.play g image{animation:mist .58s ease-out calc(var(--offset) + 1.04s) both}
.play .colon{animation:mist .55s ease-out .45s both}
@keyframes write{0%{stroke-dashoffset:1;opacity:.2}70%{opacity:.72}87%{stroke-dashoffset:0}100%{stroke-dashoffset:0;opacity:0}}
@keyframes mist{from{opacity:0}to{opacity:1}}
</style><svg viewBox="-740 -228 1480 456" role="img" aria-label="云迹表盘，点按重播"></svg>
<script>
const paths=${JSON.stringify(paths)},svg=document.querySelector("svg")
const q=new URLSearchParams(location.search)
const value=q.get("time")||"10:28"
function cloud(id,x,y,w,h){
 return ['filament','vapor'].map(layer=>
   '<image class="'+id+'" x="'+x+'" y="'+y+'" width="'+w+'" height="'+h+'" href="../app/src/main/res/drawable-nodpi/'+layer+'_'+id+'.png"/>').join('')
}
for(let i=0;i<5;i++){
 const x=[-526,-218,0,218,526][i],digit=value[i]
 svg.innerHTML+=digit===":"?cloud('colon',-48,-107,96,214):
  '<g transform="translate('+(x-120)+' -180)" style="--offset:'+(i*.105)+'s"><path pathLength="1" d="'+paths[digit]+'"/>'+cloud(digit,-48,-48,336,456)+'</g>'
}
function replay(){svg.classList.remove("play");svg.getBoundingClientRect();svg.classList.add("play")}
svg.onclick=replay
if(!q.has("still")) {
 svg.style.opacity=0
 window.onload=()=>{replay();svg.style.opacity=1; if(q.has("frame")) for(const a of document.getAnimations()){a.pause();a.currentTime=Number(q.get("frame"))}}
}
</script></html>`
writeFileSync('design/cloud.html',html)
