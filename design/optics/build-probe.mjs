// Run with node design/optics/build-probe.mjs from the SkyClock root.
// Keep the shipping app, its installed data and even its Gradle variants untouched.
import './mesh.mjs'
import { readFileSync, writeFileSync, cpSync, existsSync, mkdirSync, copyFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import assert from 'node:assert/strict'

const dst='build/optics/probe'
const art='app/src/main/java/com/justin/skyclock/content'
const source='design/optics/GlassFace.kt'
assert(existsSync(source))
mkdirSync(dst,{recursive:true})
for(const item of ['build.gradle.kts','settings.gradle.kts','gradle.properties','gradle/libs.versions.toml',
                   'app/build.gradle.kts','app/proguard-rules.pro','app/src/main','app/src/test','local.properties']) {
  if(existsSync(item)) cpSync(item,dst+'/'+item,{recursive:true})
}
function change(path,needle,replacement,output=path){
  const content=readFileSync(dst+'/'+path,'utf8')
  assert(content.includes(needle),'Recheck integration with '+path)
  writeFileSync(dst+'/'+output,content.replace(needle,replacement))
}
change('app/build.gradle.kts','applicationId = "com.justin.skyclock"','applicationId = "com.justin.skyclock.optics"')
change('app/src/main/res/values/strings.xml','天空时钟','雾镜实验')
change('app/src/main/AndroidManifest.xml','android:value="SkyClock"','android:value="SkyClockOptics"')
change(art+'/HomePage.kt','getString("face", "CLOUD")','getString("face", "GLASS")')
change(art+'/ClockArt.kt','Face.ICE, Face.SUNSET, Face.GLASS -> SculptedFace(face, value, surface)',
    'Face.ICE, Face.SUNSET -> androidx.compose.foundation.Canvas(surface) { drawClock(face, value) }\n        Face.GLASS -> GlassFace(rememberReading(face, value) ?: return, surface)')
copyFileSync(source,dst+'/'+art+'/GlassFace.kt')
copyFileSync('build/optics/optics.bin',dst+'/app/src/main/assets/optics.bin')
execFileSync('./gradlew',['-p',dst,'testDebugUnitTest','assembleDebug','lintDebug'],{stdio:'inherit'})
copyFileSync(dst+'/app/build/outputs/apk/debug/app-debug.apk','build/optics/SkyClock-Optics.apk')
