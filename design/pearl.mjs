// A gently domed satin lens with a polished shoulder. All dimensions are in
// the clock's 336×456 design grid. The face is translucent, including its rim.
import {paths,trace} from './routes.mjs'
import {execFileSync} from 'node:child_process'
const dir='app/src/main/res/drawable-nodpi/'
const s=3
const clamp=v=>Math.min(1,Math.max(0,v))
const mix=(a,b,f)=>a+(b-a)*f
const bell=x=>Math.exp(-x*x)
const smooth=x=>clamp(x)**2*(3-2*clamp(x))
let seed=13347
function rand(){return ((seed=Math.imul(1664525,seed)+1013904223|0)>>>0)/4294967296}
function lens(route,id) {
  const dot=id==='dot', w=(dot?96:336)*s,h=(dot?96:456)*s,R=dot?22:25
  // Height-field normal, gently blended where two pen strokes meet.
  const dist=new Float32Array(w*h).fill(2500),reach=45*s
  const line=dot?[[0,0]]:trace(route)
  for(let i=0;i<line.length;i+=2){
    const [a,b]=line[i],x0=(a+48)*s,y0=(b+48)*s
    for(let y=Math.max(0,Math.floor(y0-reach));y<Math.min(h,y0+reach);y++){
      const v=(y-y0)/s
      for(let x=Math.max(0,Math.floor(x0-reach));x<Math.min(w,x0+reach);x++){
        const u=(x-x0)/s,k=y*w+x
        dist[k]=Math.min(dist[k],u*u+v*v)
      }
    }
  }
  for(let k=0;k<dist.length;k++)dist[k]=R-Math.sqrt(dist[k])
  // Smooth cylinder junctions before taking normals. This prevents creases at
  // the waist of 8 and where the diagonal of 2 meets its baseline.
  let smoothField=dist.slice(),scratch=dist.slice()
  for(const step of [1,w,1,w,1,w]){
    const r=6*s
    for(let k=step*r;k<dist.length-r*step;k++){
      if(dist[k]<-5)continue
      let sum=0
      for(let j=-r;j<=r;j++)sum+=smoothField[k+step*j]
      scratch[k]=sum/(2*r+1)
    }
    ;[smoothField,scratch]=[scratch,smoothField]
  }
  const rgba=Buffer.alloc(w*h*4)
  for(let k=0;k<dist.length;k++){
    const edge=dist[k]
    if(edge < -16) continue
    const x=(k%w)/s-48,y=Math.floor(k/w)/s-48
    const cover=clamp(edge*s+.5)
    const shade=k-4*s*w-2*s>=0?dist[k-4*s*w-2*s]:-20
    const shadow=.29*smooth((shade+9)/13)*clamp((edge+16)/6)
    if(!cover){
      rgba[k*4]=25; rgba[k*4+1]=41; rgba[k*4+2]=69; rgba[k*4+3]=Math.round(shadow*255);continue
    }
    const t=clamp(1-edge/R)
    const r=smooth((edge+.25)/9)
    const gx=mix(dist[k-4]-dist[k+4],smoothField[k-4]-smoothField[k+4],r)*s/8
    const gy=mix(dist[k-4*w]-dist[k+4*w],smoothField[k-4*w]-smoothField[k+4*w],r)*s/8
    const bend=.25*t+.75*t**5
    const nx=gx*bend,ny=gy*bend
    const nz=Math.sqrt(Math.max(0,1-nx*nx-ny*ny))
    const rx=2*nx*nz+.0013*x,ry=2*ny*nz+.00105*y-.21
    const up=-gy*.86-gx*.5, down=-up
    const bevel=smooth((10-edge)/9)
    const grain=(rand()+rand()-1)*5
    // Broad sky and floor reflections, thin highlight strips, reflected horizon.
    const diffuse=.46-.24*ry-.11*rx+.22*bell((rx+.48+ry*.49)/.38)
    const sky=smooth((.04-ry)/.12)
    const horizon=bell((ry-.125-.13*rx)/(.085+.14*(1-bevel)))
    const box=bell((ry+.42+.34*rx)/(.06+.24*(1-bevel)))
    const stripe=bell((rx-.66+ry*.4)/.115)*bevel
    const caustic=bell((edge-3.65)/1.22)*clamp(.43+down*.82)
    const bright=bell((edge-1.0)/.7)*(.44+.6*Math.abs(up))
    const tight=bell((edge-2.0)/1.4)*clamp(up)
    const glint=clamp(bright+tight*.88+caustic+box*.44+stripe*.64)
    const body=clamp(.45+diffuse*.6+.18*sky-horizon*.45)
    const shell=clamp(.14+.65*sky+.31*diffuse-.56*horizon-.27*bell((edge-5)/1.8))
    const light=mix(body,shell,.89*bevel)
    const warmth=bell((rx+.79)/.42)*bell((ry-.39)/.4)
    const opacity=clamp(.30+.32*bevel+.20*horizon+.29*glint+.09*box+.12*(1-light))
    const a=opacity*cover+shadow*(1-cover)
    const v=[mix(62,242,light)+warmth*56,mix(85,248,light)+warmth*16,mix(118,255,light)-warmth*17]
    for(let c=0;c<3;c++)rgba[k*4+c]=Math.round(255*clamp((mix(v[c],255,glint)+grain)/255))
    rgba[k*4+3]=Math.round(a*255)
  }
  execFileSync('magick',['-size',w+'x'+h,'-depth','8','rgba:-','-strip','PNG32:'+dir+'lens_'+id+'.png'],{input:rgba})
}
paths.forEach(lens)
lens(null,'dot')
