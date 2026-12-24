#!/bin/bash
set -eo pipefail
cd "$(dirname "$0")/.."
./gradlew :app:compileDebugKotlin
mkdir -p build
node --input-type=module <<'JS'
import {paths,trace} from './design/routes.mjs'
import {writeFileSync} from 'node:fs'
const b=Buffer.alloc(640*8*10)
paths.forEach((path,n)=>{
 const p=trace(path),len=[0]
 for(let i=1;i<p.length;i++)len.push(len[i-1]+Math.hypot(p[i][0]-p[i-1][0],p[i][1]-p[i-1][1]))
 let j=0
 for(let k=0;k<640;k++){
  while(j<len.length-1&&len[j]<len.at(-1)*k/639)j++
  for(let i=0;i<2;i++)b.writeFloatBE(p[j][i],n*5120+8*k+4*i)
 }
})
writeFileSync('build/preview-anchors.dat',b)
JS
cp="app/build/tmp/kotlin-classes/debug:$(find ~/.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.1.20 -name 'kotlin-stdlib-2.1.20.jar' |head -1)"
fps=60
duration=12
transition_start=7
java -Djava.awt.headless=true -cp "$cp" design/PreviewSky.java "$fps" "$duration" "$transition_start" | \
  ffmpeg -loglevel error -y -f rawvideo -pix_fmt bgr24 -s 1600x640 -r "$fps" -i - \
  -an -pix_fmt yuv420p -vcodec libx264 -crf 14 -preset fast -movflags faststart design/motion.mp4
