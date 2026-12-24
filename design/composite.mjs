// Match the launcher validator's straight-alpha rounding on the cloud's opaque sky.
import {execFileSync} from 'node:child_process'
const dir = 'design/assets/app-icon/'
const raw = name => execFileSync('magick',[dir+name+'.png','-depth','8','rgba:-'],{maxBuffer:5000000})
const sky = raw('icon_bg'), hands = raw('icon_fg2')
for(let i=0; i<sky.length;i+=4) {
  const a = hands[i+3]
  if (a===0) continue
  if (sky[i+3]!==255) throw Error('Foreground outside sky')
  for(let c=i;c<i+3;c++) sky[c] = Math.round((hands[c]*a+sky[c]*(255-a))/255)
}
execFileSync('magick',['-size','1024x1024','-depth','8','rgba:-','-profile','/System/Library/ColorSync/Profiles/Display P3.icc', 'PNG32:'+dir+'icon_preview.png'],{input:sky})
