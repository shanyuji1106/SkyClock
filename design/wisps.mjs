import {execFileSync} from 'node:child_process'
const out = 'app/src/main/res/drawable-nodpi/'
// Fixed initial state preserves the three shipped wisp textures.
let seed=2031760551
const rand=()=>((seed=Math.imul(1664525,seed)+1013904223|0)>>>0)/4294967296
const gauss=()=>rand()+rand()+rand()+rand()-2
const clamp=x=>Math.min(1,Math.max(0,x))
function save(name,w,h,buffer){
  execFileSync('magick',['-size',w+'x'+h,'-depth','8','rgba:-','-strip','PNG32:'+out+name+'.png'],{input:buffer})
}

// Small translucent clouds with irregular, soft edges for the drifting phase.
for(let n=0;n<3;n++){
  const w=144,buf=Buffer.alloc(w*w*4),a=new Float32Array(w*w)
  for(let i=0;i<270;i++){
    const r=1.5+rand()**4*19,x=w*(.5+.29*gauss())
    const y=w*(.5+.094*gauss())+9*Math.sin(x/23+n)+4*Math.sin(x/13-n)
    const stretch=1+rand()*1.65
    for(let j=0;j<w;j++)for(let k=0;k<w;k++)
      a[j*w+k]+=.24*Math.exp(-(((k-x)/stretch)**2+(j-y)**2)/(r*r))
  }
  for(let j=0;j<w;j++)for(let k=0;k<w;k++){
    const p=j*w+k,d=Math.hypot(k-72,(j-72)*1.55)/72
    buf[4*p]=215+Math.round(40*clamp(.97-j/w+.22*a[p]))
    buf[4*p+1]=buf[4*p]*.6+102
    buf[4*p+2]=255
    const fibers=.76+.16*Math.sin(j*.87+Math.sin(k*.17+n)+2*Math.sin(k*.065))+.08*gauss()
    buf[4*p+3]=Math.round(255*clamp(1-d*d)*clamp(fibers)*(1-Math.exp(-a[p]*.9)))
  }
  save('wisp_'+n,w,w,buf)
}
