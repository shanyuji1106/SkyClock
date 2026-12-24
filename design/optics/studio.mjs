// Small linear RGBE environment used only for the glass. No background plane.
// Slanted cool skylight, warm bounce and narrow studio highlights.
import { writeFileSync } from 'node:fs'
const w=512,h=256
const header=Buffer.from('#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y '+h+' +X '+w+'\n')
const rows=[header]
const band=(a,b)=>Math.exp(-(a*a)/(b*b))
for(let j=0;j<h;j++){
  const latitude=Math.PI*(.5-(j+.5)/h)
  const row=Buffer.alloc(w*4)
  for(let i=0;i<w;i++){
    const azimuth=2*Math.PI*((i+.5)/w-.5)
    const y=Math.sin(latitude), x=Math.sin(azimuth)*Math.cos(latitude),z=Math.cos(azimuth)*Math.cos(latitude)
    const a=y-.29*x+.08*z
    const soft=band(a-.42,.31)*.26
    const sky=band(a-.56,.065)*1.95+band(a-.64,.019)*4.7
    const fill=band(a+.48,.114)*.57+band(a+.52,.026)*1.55
    const strip=band(x+.2*y-.65,.04)*2.3+band(x-.33*y+.52,.055)*1.5
    const glow=band(a-.025,.062)*.23
    const b=.052+soft+strip
    const rgb=[b*.86+sky*.86+fill+glow*.8,b*.96+sky*.94+fill*.8+glow*.95,b+sky+fill*.68+glow]
    const e=Math.floor(Math.log2(Math.max(...rgb)))+1
    for(let c=0;c<3;c++)row[c*w+i]=Math.floor(rgb[c]*2**(8-e))
    row[3*w+i]=128+e
  }
  rows.push(Buffer.from([2,2,w>>8,w&255]))
  for(let b=0;b<row.length;b+=128)rows.push(Buffer.from([128]),row.subarray(b,b+128))
}
writeFileSync('app/src/main/assets/softbox.hdr',Buffer.concat(rows))
