import Foundation
import CoreGraphics
import ImageIO

let colors = CGColorSpace(name: CGColorSpace.displayP3)!
func context(_ scale: Int) -> CGContext {
    let n = scale*1024
    return CGContext(data:nil,width:n,height:n,bitsPerComponent:8,bytesPerRow:n*4,
        space:colors,bitmapInfo:CGImageAlphaInfo.premultipliedLast.rawValue)!
}
func color(_ hex: Int) -> CGColor {
    CGColor(colorSpace:colors,components:[CGFloat(hex>>16)/255,CGFloat(hex>>8 & 255)/255,CGFloat(hex & 255)/255,1])!
}
let bounds = CGRect(x:0,y:0,width:1024,height:1024)
func render(_ subject: Bool) -> CGImage {
    let c = context(4)
    c.translateBy(x:0,y:4096)
    c.scaleBy(x:4,y:-4)
    func gradient(_ stops:[Int], _ locations:[CGFloat], _ a:CGFloat, _ b:CGFloat) {
        c.saveGState()
        c.clip()
        let g = CGGradient(colorsSpace:colors, colors:stops.map(color) as CFArray, locations:locations)!
        c.drawLinearGradient(g,start:CGPoint(x:512,y:a),end:CGPoint(x:512,y:b),
            options:[.drawsBeforeStartLocation,.drawsAfterEndLocation])
        c.restoreGState()
    }
    if subject {
        c.move(to:CGPoint(x:322,y:738))
        c.addCurve(to:CGPoint(x:274,y:422),control1:CGPoint(x:118,y:738),control2:CGPoint(x:91,y:478))
        c.addCurve(to:CGPoint(x:725,y:462),control1:CGPoint(x:322,y:193),control2:CGPoint(x:699,y:171))
        c.addCurve(to:CGPoint(x:717,y:738),control1:CGPoint(x:927,y:475),control2:CGPoint(x:905,y:738))
        c.closePath()
        gradient([0xffffff,0xf7feff,0xcaeeff],[0,0.53,1],265,738)
        c.setLineWidth(53)
        c.setLineCap(.round)
        c.setLineJoin(.round)
        c.move(to:CGPoint(x:503,y:378))
        c.addLine(to:CGPoint(x:503,y:531))
        c.addLine(to:CGPoint(x:603,y:595))
        c.replacePathWithStrokedPath()
        gradient([0x194193,0x1274cb],[0,1],352,622)
    } else {
        c.addEllipse(in:bounds)
        gradient([0x2456e5,0x1eaafc,0x80e8ff],[0,0.60,1],0,1024)
        c.addEllipse(in:CGRect(x:545,y:211,width:256,height:256))
        gradient([0xfff9be,0xffae47],[0,1],211,467)
    }
    let small = context(1)
    let src = c.data!.assumingMemoryBound(to: UInt8.self)
    let dst = small.data!.assumingMemoryBound(to: UInt8.self)
    for y in 0..<1024 { for x in 0..<1024 { for index in 0..<4 {
        var sum = 0
        for dy in 0..<4 {
            let off = ((y*4+dy)*4096+x*4)*4+index
            for dx in 0..<4 { sum += Int(src[off+4*dx]) }
        }
        dst[(y*1024+x)*4+index] = UInt8((sum+8)/16)
    } } }
    return small.makeImage()!
}
func save(_ image:CGImage, _ name:String) {
    let url = URL(fileURLWithPath:"design/assets/app-icon/icon_"+name+".png")
    let dst=CGImageDestinationCreateWithURL(url as CFURL,"public.png" as CFString,1,nil)!
    CGImageDestinationAddImage(dst,image,nil)
    precondition(CGImageDestinationFinalize(dst))
}
let sky = render(false), clock = render(true)
let preview = context(1)
preview.draw(sky,in:bounds)
preview.draw(clock,in:bounds)
save(sky,"bg")
save(clock,"fg2")
save(preview.makeImage()!,"preview")
