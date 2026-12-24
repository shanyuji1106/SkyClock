// Render the pen routes as narrow, wind-sheared trails. No source photographs.
// From the project root: node design/cirrus.mjs (requires ImageMagick).
import {paths, trace} from './routes.mjs'
import {execFileSync} from 'node:child_process'
const s=2.5,w=336*s,h=456*s
let seed=813
const field=Float32Array.from({length:65536},()=>((seed=Math.imul(seed,1664525)+1013904223|0)/2147483648))
const at=(x,y)=>field[(x&255)+((y&255)<<8)]
const smooth=x=>x*x*(3-2*x)
const mix=(x,y,t)=>x+(y-x)*t
function noise(x,y){
  const a=Math.floor(x),b=Math.floor(y),t=smooth(x-a)
  return mix(mix(at(a,b),at(a+1,b),t),mix(at(a,b+1),at(a+1,b+1),t),smooth(y-b))
}
function mist(x,y){
  return noise(x,y)+.48*noise(2.05*x,2.05*y)+.23*noise(4.3*x,4.3*y)+.1*noise(9*x,9*y)+.045*noise(19*x,19*y)
}
const bell=t=>Math.exp(-t*t)
const clamp=t=>Math.max(0,Math.min(t,1))
function cloudPixel(pixels,i,light,alpha){
  pixels[4*i]=Math.round(165+light*71)
  pixels[4*i+1]=Math.round(185+light*54)
  pixels[4*i+2]=Math.round(204+light*37)
  pixels[4*i+3]=Math.round(alpha*255)
}
// This translucent layer is sampled separately from the stationary lettering.
// Keep the wisps outside the dense stroke, with margin for the strongest gust.
function strand(x,y,d,eddy,flow,dust){
  const drift=mist(.036*x+eddy*.22,.042*y+flow*.18)
  const ridge=mist(.064*x+.33*flow,.41*d+.13*y+1.52*drift+.85*eddy)
  const lace=clamp(.31+.63*ridge+.27*eddy+.12*dust)
  const reach=Math.abs(d)-17-4.4*drift-2.4*eddy
  const body=bell(reach/7.6)*(.08+.92*lace)
  const flyaway=bell((reach-6)/9.2)*lace*lace
  const shape=smooth(clamp((Math.abs(d)-13)/7))*smooth(clamp((42-Math.abs(d))/10))
  // Roll off dense curls so they never look like a moving second stroke.
  const opacity=shape*clamp(.78+.5*drift+.26*flow)*(.39*body+.24*flyaway)
  return .36*Math.tanh(3.25*opacity)
}
function saveStrands(name,width,height,pixels){
  // The diffuse layer needs half the linear resolution of the sharp core.
  execFileSync('magick',['-size',width+'x'+height,'-depth','8','rgba:-','-filter','Triangle',
    '-resize','50%','-strip','PNG32:app/src/main/res/drawable-nodpi/filament_'+name+'.png'],{input:pixels})
}
function render(path,index){
  // Closest point and path tangent for each texel near the continuous stroke.
  const dist=new Float32Array(w*h).fill(2500),side=new Float32Array(w*h)
  const points=trace(path)
  for(let i=0;i<points.length;i+=3){
    const [a,b]=points[i], cx=(a+48)*s,cy=(b+48)*s
    const [x0,y0]=points[Math.max(i-2,0)],[x1,y1]=points[Math.min(i+2,points.length-1)]
    const dx=x1-x0,dy=y1-y0
    for(let y=Math.max(0,Math.floor(cy-120));y<Math.min(h,cy+120);y++){
      const yy=(y-cy)/s
      for(let x=Math.max(0,Math.floor(cx-120));x<Math.min(w,cx+120);x++){
        const k=y*w+x,xx=(x-cx)/s,r=xx*xx+yy*yy
        if(r<dist[k]){dist[k]=r;side[k]=dx*yy-dy*xx>0?1:-1}
      }
    }
  }
  const pixels=Buffer.alloc(w*h*4),edgePixels=Buffer.alloc(w*h*4)
  for(let i=0;i<dist.length;i++){
    if(dist[i]>2116)continue
    const x=(i%w)/s+index*430,y=Math.floor(i/w)/s,d=side[i]*Math.sqrt(dist[i])
    const large=mist(x*.025,y*.025), eddy=mist(x*.088+large*.9,y*.088+large*.8)
    const flow=mist(x*.22+eddy*.6,y*.22+large)
    const drift=d+large*5+eddy*2.8+flow*1.5
    const dust=mist(x*.45+eddy,y*.45+flow)
    // Keep structure inside the stroke, including areas that used to clip to white.
    const radius=7.2+.72*large+.55*eddy
    const main=bell((d+.48*flow)/radius)
    const cloud=clamp(.59+eddy*.35+flow*.24+dust*.21)*bell(drift/12.5)
    const filaments=clamp(.33+mist(.032*x+eddy*.28,.027*y+drift*.7)*.38+flow*.105)
    const veil=filaments*bell(drift/20)*(.84+large*.24)
    const density=.91*main+.50*cloud+.35*veil
    const alpha=.90*(1-Math.exp(-1.93*density))*clamp((46-Math.abs(d))/10)
    const up=clamp(.5+(dist[i+3*w]-dist[i-3*w])/(8*radius))-.5
    const light=clamp(.24+.22*main+.15*cloud+.115*eddy+.083*flow+.057*dust+.16*up)
    cloudPixel(pixels,i,light,alpha)
    if(Math.abs(d)>13) cloudPixel(edgePixels,i,clamp(light+.11),strand(x,y,d,eddy,flow,dust))
  }
  saveStrands(index,w,h,edgePixels)
  execFileSync('magick',['-size',w+'x'+h,'-depth','8','rgba:-','-strip','PNG32:app/src/main/res/drawable-nodpi/vapor_'+index+'.png'],{input:pixels})
}
// Two separate knots of wind-sheared vapour, aligned at y = ±67. Render
// at 4x so even the largest 5400px clock can sample the small curls directly.
function renderColon(){
  const scale=4,width=96*scale,height=214*scale
  const pixels=Buffer.alloc(width*height*4),edgePixels=Buffer.alloc(width*height*4)
  for(let i=0;i<width*height;i++){
    const x=(i%width+.5)/scale-48,y0=(Math.floor(i/width)+.5)/scale-107
    const lower=y0>0,y=y0-(lower?67:-67)
    if(Math.abs(y)>=40)continue
    const u=x+(lower?176:45),v=y+(lower?91:126)
    const air=mist(.057*u,.057*v),eddy=mist(.146*u+.7*air,.146*v+.4*air)
    const flow=mist(.29*u+.51*eddy,.29*v+.51*air),dust=mist(.56*u+.4*flow,.56*v)
    const dx=x+1.65*air+.86*eddy+.37*flow
    const dy=y+.10*x+1.22*eddy+.60*flow+.24*dust
    const puff=(cx,cy,rx,ry)=>bell((dx-cx)/rx)*bell((dy-cy)/ry)
    const core=puff(0,0,10.5,9.2)
    const crown=lower?puff(4,-5,6,6)+.64*puff(-8,1,6,5)
                     :puff(-3,-4,6,7)+.68*puff(7,1,7,5)
    const cloud=clamp(.60+.33*eddy+.24*flow+.20*dust)
    const threads=mist(.043*u+.34*eddy,.59*dy+.5*air+.17*flow)
    const veil=clamp(.32+.44*threads+.14*flow)*bell(dx/22)*bell((dy+3*air)/11)
    const density=.96*core+.49*crown+.60*cloud*puff(0,0,15,12)+.48*veil
    const edge=clamp((46-Math.abs(x))/10)*clamp((39-Math.abs(y))/10)
    const alpha=.90*(1-Math.exp(-1.93*density))*edge
    const light=clamp(.24+.22*core+.12*cloud+.115*eddy+.083*flow+.057*dust-.08*dy/10)
    cloudPixel(pixels,i,light,alpha)
    const r=Math.hypot(x*.88,y*1.18)
    const strands=strand(u,v,r+1.2*eddy,eddy,flow,dust)*clamp(.75+.45*threads)
    cloudPixel(edgePixels,i,clamp(light+.10),strands*edge)
  }
  saveStrands('colon',width,height,edgePixels)
  execFileSync('magick',['-size',width+'x'+height,'-depth','8','rgba:-','-strip',
    'PNG32:app/src/main/res/drawable-nodpi/vapor_colon.png'],{input:pixels})
}
if(!process.argv.includes('--colon-only'))paths.forEach(render)
renderColon()
