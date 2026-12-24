import {readFileSync} from 'node:fs'
const source=readFileSync('app/src/main/java/com/justin/skyclock/content/Cirrus.kt','utf8')
export const paths=[...source.matchAll(/"(M[^"]+)"/g)].map(m=>m[1])
const s=2.5
export function trace(path){
  const parts=path.match(/[MLC]|-?\d+/g)
  const points=[]
  while(parts.length){
    const op=parts.shift()
    if(op==='M'){points.push([+parts.shift(),+parts.shift()]);continue}
    const [x,y]=points.at(-1)
    const [a,b,c,d,e,f]=parts.splice(0,op==='L'?2:6).map(Number)
    const n=op==='L'?Math.ceil(Math.hypot(a-x,b-y)*s*2):1024
    for(let j=1;j<=n;j++){
      const t=j/n,u=1-t
      const coord=(v,p,q,r)=>op==='L'?v*u+p*t:v*u*u*u+3*p*t*u*u+3*q*t*t*u+r*t*t*t
      points.push([coord(x,a,c,e),coord(y,b,d,f)])
    }
  }
  return points
}
