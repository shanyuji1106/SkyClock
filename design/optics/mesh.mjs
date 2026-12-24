// The Android probe and optical comparison share the same geometry and normals.
// Run from the SkyClock project root. All fields in the output are big-endian.
import { paths, trace } from '../routes.mjs'
import { mkdirSync, readFileSync, writeFileSync, existsSync } from 'node:fs'
import assert from 'node:assert/strict'

const out = 'build/optics'
mkdirSync(out,{recursive:true})
const nx=81, ny=105, nz=14, pitch=4.5, dz=2.65
const plane=nx*ny, jumps=[1,nx,plane], radius=23
function section(n,finish){
  // Filter a single union field so intersections in 3, 4, 6, 8 and 9 fuse
  // instead of producing overlapping transparent tubes.
  const d2=new Float64Array(plane).fill(65*65)
  const samples=n===10 ? [[120,112],[120,248]] : trace(paths[n])
  for (const [x,y] of samples){
    const cx=(x-120)/pitch + (nx-1)/2, cy=(180-y)/pitch + (ny-1)/2
    for(let j=Math.max(0,Math.floor(cy)-18);j<=Math.min(ny-1,Math.ceil(cy)+18);j++){
      for(let i=Math.max(0,Math.floor(cx)-18);i<=Math.min(nx-1,Math.ceil(cx)+18);i++){
        const s=i+j*nx
        d2[s]=Math.min(d2[s], ((i-cx)**2+(j-cy)**2)*pitch*pitch)
      }
    }
  }
  const sigma=4.6
  const w=Array.from({length:9},(_,i)=>Math.exp(-.5*((i-4)*pitch/sigma)**2))
  const sum=w.reduce((a,b)=>a+b)
  for(const step of [1,nx]){
    const source=d2.slice()
    for(let k=0;k<plane;k++){
      const pos=step===1 ? k%nx : Math.floor(k/nx)
      if(pos<4||pos>=(step===1?nx:ny)-4)continue
      let value=0
      for(let j=-4;j<=4;j++)value+=source[k+j*step]*w[j+4]
      d2[k]=value/sum
    }
  }
  const r=finish==='ice'?(n===10?23:28):finish==='gold'?(n===10?17:20):n===10?19:radius
  // Flatten the crown slightly. Round the shoulder tightly at grazing angles.
  return d2.map(d=>{
    const u=Math.max(0,d-sigma*sigma)/(r*r)
    if(finish==='ice')return .30*u+.70*u*u-1
    if(finish==='gold')return .56*u+.44*u*u-1+.16*Math.exp(-u/.049)
    return .63*u+.37*u*u-1
  })
}

function make(n,finish='glass'){
  const profile=section(n,finish)
  const field=new Float64Array(plane*nz)
  for(let k=0;k<field.length;k++){
    const z=(Math.floor(k/plane)-(nz-1)/2)*dz
    field[k]=profile[k%plane]+(z/15)**2
  }
  const nodes=new Int32Array(field.length).fill(-1)
  const xyz=[], norm=[], indices=[]
  // Surface nets. Average edge crossings within a voxel, then join neighbors
  // around each crossing once. Corner normal continuity matters for speculars.
  const offsets=[0,1,nx,1+nx,plane,1+plane,nx+plane,1+nx+plane]
  for(let z=0;z<nz-1;z++)for(let y=0;y<ny-1;y++)for(let x=0;x<nx-1;x++){
    const k=x+y*nx+z*plane, inside=field[k]<0
    if(!offsets.some(t=>(field[k+t]<0)!==inside))continue
    let count=0
    const p=[0,0,0], g=[0,0,0]
    for(let o=0;o<8;o++)for(let a=0;a<3;a++){
      if(o&(1<<a)) continue
      const i=k+offsets[o], j=i+jumps[a]
      if((field[i]<0)===(field[j]<0)) continue
      const t=field[i]/(field[i]-field[j])
      count++
      for(let b=0;b<3;b++){
        p[b]+=b===a?t:((o>>b)&1)
        const s=jumps[b]
        if(b===2)g[b]+=2*((z+(b===a?t:((o>>b)&1))-(nz-1)/2)*dz)/225
        else g[b]+=((1-t)*(field[i+s]-field[i-s])+t*(field[j+s]-field[j-s]))/(2*pitch)
      }
    }
    nodes[k]=xyz.length/3
    xyz.push((x+p[0]/count-(nx-1)/2)*pitch*.001,
      (y+p[1]/count-(ny-1)/2)*pitch*.001,(z+p[2]/count-(nz-1)/2)*dz*.001)
    const length=Math.hypot(...g)
    norm.push(...g.map(v=>v/length))
    for(let a=0;a<3;a++){
      if((field[k+jumps[a]]<0)===inside)continue
      const u=jumps[(a+1)%3], v=jumps[(a+2)%3]
      const A=nodes[k],B=nodes[k-u],C=nodes[k-u-v],D=nodes[k-v]
      if(inside)indices.push(A,B,C,A,C,D)
      else indices.push(A,D,C,A,C,B)
    }
  }
  verify(n,xyz,norm,indices)
  const outer=encode(xyz,norm,indices)
  if(finish!=='glass')return outer
  // The inner surface uses a refracted light direction at normal incidence
  // as its reference. The runtime reflects each eye's view about this half
  // vector, providing a parallax approximation for our own lighting only.
  const innerPos=[], half=[], triangles=[], remap=new Map(), eta=1/1.48
  for(let k=0;k<indices.length;k+=3){
    const face=indices.slice(k,k+3)
    if(face.some(i=>norm[i*3+2]<.001))continue
    for(const i of face){
      if(!remap.has(i)){
        remap.set(i,innerPos.length/3)
        const [x,y,z]=xyz.slice(i*3,i*3+3)
        const [a,b,c]=norm.slice(i*3,i*3+3)
        const offset=eta*c-Math.sqrt(1-eta*eta*(1-c*c))
        const hx=a*offset, hy=b*offset, hz=1+eta-c*offset
        const len=Math.hypot(hx,hy,hz)
        half.push(hx/len,hy/len,hz/len)
        innerPos.push(x-.002*a,y-.002*b,z*.31-.002)
      }
      triangles.push(remap.get(i))
    }
  }
  assert(half.every(Number.isFinite)&&triangles.length>0&&innerPos.length<xyz.length)
  return {outer,inner:encode(innerPos,half,triangles)}
}

function encode(xyz,norm,indices){
  const buf=Buffer.alloc(8+(xyz.length+norm.length+indices.length)*4)
  let cursor=buf.writeInt32BE(xyz.length/3)
  cursor=buf.writeInt32BE(indices.length,cursor)
  for(const values of [xyz,norm]) for(const v of values)cursor=buf.writeFloatBE(v,cursor)
  for(const i of indices)cursor=buf.writeInt32BE(i,cursor)
  return buf
}

function verify(n,pos,norm,tri){
  const N=pos.length/3
  assert(N>0&&N<65535&&norm.length===pos.length)
  assert(pos.every((p,i)=>Math.abs(p)<=[.166,.221,.015][i%3]))
  for(let i=0;i<N;i++)assert(Math.abs(Math.hypot(...norm.slice(i*3,i*3+3))-1)<1e-5)
  const edges=new Map()
  for(let i=0;i<tri.length;i+=3){
    const [a,b,c]=tri.slice(i,i+3)
    for(const [s,t] of [[a,b],[b,c],[c,a]]){
      assert(s>=0&&s<N&&s!==t)
      const key=s*N+t
      assert(!edges.has(key),'Duplicate oriented edge')
      edges.set(key,true)
    }
    const [u,v]=[b,c].map(q=>[0,1,2].map(j=>pos[3*q+j]-pos[3*a+j]))
    const dot=[0,1,2].reduce((acc,j)=>{
      const r=(j+1)%3,s=(j+2)%3
      return acc+(u[r]*v[s]-u[s]*v[r])*(norm[3*a+j]+norm[3*b+j]+norm[3*c+j])
    },0)
    assert(dot>0,'Inverted face on '+n)
  }
  for(const index of edges.keys())assert(edges.has((index%N)*N+Math.floor(index/N)),'Open edge')
  console.log((n===10?':':n)+'  '+N+' vertices  '+tri.length/3+' triangles')
}

const pairs=Array.from({length:11},(_,i)=>make(i))
const glyphs=pairs.map(p=>p.outer)
const bundle=Buffer.concat(pairs.flatMap(p=>[p.outer,p.inner]))
const assets='app/src/main/assets'
mkdirSync(assets,{recursive:true})
writeFileSync(assets+'/lenses.bin',bundle)
for(const name of ['ice','gold']){
  console.log(name)
  const deck=Array.from({length:11},(_,i)=>make(i,name))
  writeFileSync(assets+'/'+name+'.bin',Buffer.concat(deck))
}
const meshes=Buffer.concat(glyphs)
writeFileSync(out+'/optics.bin',meshes)
const template='design/optics/demo-template.html'
if(existsSync(template))writeFileSync('design/optics/compare.html',
  readFileSync(template,'utf8').replace('__MESH_DATA__',Buffer.concat([1,0,10,2,8].map(i=>glyphs[i])).toString('base64')))
