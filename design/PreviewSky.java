import com.justin.skyclock.content.*;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.*;
import javax.imageio.ImageIO;
import java.io.*;

class PreviewSky {
    static final int W=1600,H=640;
    static final float[][] anchors=new float[10][1280];
    static final Glyph[] glyphs=new Glyph[10];
    static final BufferedImage[] puffs=new BufferedImage[3];
    static final int[] pos={-526,-218,0,218,526};
    static final String BEFORE="10:29", AFTER="10:30";
    static final SkyPhase phase=new SkyPhase(false,false);
    static final Drift[] fields=new Drift[pos.length];
    static final FlowLayer[] layers=new FlowLayer[pos.length];
    static BufferedImage load(String name)throws Exception {
        return ImageIO.read(new File("app/src/main/res/drawable-nodpi/"+name+".png"));
    }
    static void alpha(Graphics2D g,float a){g.setComposite(AlphaComposite.SrcOver.derive(a));}

    // Convert the high-resolution artwork once. Interpolate premultiplied
    // channels so that invisible black pixels never tint a thin cloud edge.
    static int[] pixels(BufferedImage image) {
        return ((DataBufferInt)image.getRaster().getDataBuffer()).getData();
    }
    static BufferedImage texture(String name,FlowLayer layer)throws Exception {
        var image=new BufferedImage(layer.w,layer.h,BufferedImage.TYPE_INT_ARGB_PRE);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(load(name),0,0,layer.w,layer.h,null);
        g.dispose();
        return image;
    }
    record Glyph(BufferedImage body,int[] filaments) {
        static Glyph read(String suffix,FlowLayer layer)throws Exception {
            return new Glyph(texture("vapor_"+suffix,layer),pixels(texture("filament_"+suffix,layer)));
        }
    }
    static int mix(int a,int b,int f) {
        // Linear interpolation of two pairs of bytes with 8-bit weights.
        int mask=0x00ff00ff;
        int rb=((a&mask)*(256-f)+(b&mask)*f+0x00800080)>>>8;
        int ag=(((a>>>8)&mask)*(256-f)+((b>>>8)&mask)*f+0x00800080);
        return (rb&mask)|(ag&~mask);
    }
    static float bilinear(float[] v,int i,int stride,float u,float t) {
        float top=v[i]+u*(v[i+2]-v[i]);
        float bottom=v[i+stride]+u*(v[i+stride+2]-v[i+stride]);
        return top+t*(bottom-top);
    }
    static class FlowLayer {
        final CloudFlow flow;
        final int w,h,cols,rows,stride;
        final float[] displacement;
        final BufferedImage image;
        final int[] output;
        FlowLayer(int slot) {
            flow=new CloudFlow(slot);
            w=flow.getWidth();
            h=flow.getHeight();
            cols=flow.getColumns();
            rows=flow.getRows();
            stride=2*(cols+1);
            displacement=new float[stride*(rows+1)];
            image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB_PRE);
            output=pixels(image);
        }
        void sample(double seconds) {
            flow.sample(seconds);
            float[] xy=flow.getXy();
            for(int y=0;y<=rows;y++)for(int x=0;x<=cols;x++){
                int i=y*stride+x*2;
                displacement[i]=xy[i]-(float)x*w/cols;
                displacement[i+1]=xy[i+1]-(float)y*h/rows;
            }
        }
        void draw(Graphics2D g,Glyph glyph,int top,float opacity) {
            if(opacity<=0)return;
            int[] source=glyph.filaments();
            float sx=(float)cols/w,sy=(float)rows/h;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                // Invert p = q + displacement(q) at each destination centre.
                // Two refinements suffice for this gentle, continuous flow.
                float px=x+.5f,py=y+.5f,qx=px,qy=py;
                for(int pass=0;pass<2;pass++){
                    float gx=Math.clamp(qx*sx,0f,(float)cols);
                    float gy=Math.clamp(qy*sy,0f,(float)rows);
                    int col=Math.min((int)gx,cols-1),row=Math.min((int)gy,rows-1);
                    int i=row*stride+2*col;
                    qx=px-bilinear(displacement,i,stride,gx-col,gy-row);
                    qy=py-bilinear(displacement,i+1,stride,gx-col,gy-row);
                }
                float u=Math.clamp(qx-.5f,0f,w-1f),v=Math.clamp(qy-.5f,0f,h-1f);
                int ix=Math.min((int)u,w-2),iy=Math.min((int)v,h-2),i=iy*w+ix;
                int a=source[i],b=source[i+1],c=source[i+w],d=source[i+w+1];
                int fx=Math.round((u-ix)*256),fy=Math.round((v-iy)*256);
                output[y*w+x]=(a|b|c|d)==0?0:mix(mix(a,b,fx),mix(c,d,fx),fy);
            }
            alpha(g,opacity);
            g.drawImage(image,-48,top,null);
            // The body shares the fade, but stays fixed above the moving strands.
            g.drawImage(glyph.body(),-48,top,null);
        }
    }
    static void render(double seconds,float t,BufferedImage frame,Glyph colon) {
        var g=frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setPaint(new GradientPaint(0,0,new Color(0x2063aa),480,820,new Color(0x75bde6)));
        g.fillRect(0,0,W,H);
        g.translate(W/2,H/2);
        g.scale(1.094,1.094);
        for(int i=0;i<pos.length;i++){
            var layer=layers[i];
            layer.sample(seconds);
            if(i==2){
                layer.draw(g,colon,-107,1);
                continue;
            }
            int d=AFTER.charAt(i)-'0',a=BEFORE.charAt(i)-'0';
            g.translate(pos[i]-120,-180);
            if(d==a)layer.draw(g,glyphs[d],-48,1);
            else {
                var field=fields[i];
                field.sample(t);
                layer.draw(g,glyphs[a],-48,phase.oldAlpha(t));
                float alpha=phase.particleAlpha(t);
                if(alpha>0)for(int j=0;j<field.getCount();j++){
                    float x=field.getXy()[j*2],y=field.getXy()[j*2+1];
                    double w=field.getDiameter()[j],h=w*.78;
                    alpha(g,alpha*field.getOpacity()[j]);
                    var sprite=puffs[j%3];
                    var local=AffineTransform.getTranslateInstance(x-w/2,y-h/2);
                    local.scale(w/sprite.getWidth(),h/sprite.getHeight());
                    g.drawImage(sprite,local,null);
                }
                layer.draw(g,glyphs[d],-48,phase.newAlpha(t));
            }
            g.translate(120-pos[i],180);
        }
        g.dispose();
    }
    public static void main(String[]args)throws Exception {
        for(int i=0;i<layers.length;i++)layers[i]=new FlowLayer(i);
        try(var file=new DataInputStream(new BufferedInputStream(new FileInputStream("build/preview-anchors.dat")))){
            for(int n=0;n<10;n++){
                for(int j=0;j<1280;j++)anchors[n][j]=file.readFloat();
                glyphs[n]=Glyph.read(Integer.toString(n),layers[0]);
            }
        }
        for(int i=0;i<pos.length;i++){
            if(BEFORE.charAt(i)==AFTER.charAt(i))continue;
            int a=BEFORE.charAt(i)-'0',d=AFTER.charAt(i)-'0';
            fields[i]=new Drift(false,4921+37*i+d,anchors[a],anchors[d]);
        }
        for(int j=0;j<3;j++){
            puffs[j]=load("wisp_"+j);
            var tint=new RescaleOp(new float[]{211/255f,227/255f,241/255f,1f},new float[4],null);
            tint.filter(puffs[j],puffs[j]);
        }
        var colon=Glyph.read("colon",layers[2]);
        var frame=new BufferedImage(W,H,BufferedImage.TYPE_3BYTE_BGR);
        int fps=Integer.parseInt(args[0]),duration=Integer.parseInt(args[1]);
        double start=Double.parseDouble(args[2]);
        for(int i=0;i<duration*fps;i++){
            double seconds=(double)i/fps;
            float progress=(float)((seconds-start)*1000/DriftKt.CLOCK_CHANGE_MS);
            render(seconds,Math.clamp(progress,0f,1f),frame,colon);
            System.out.write(((DataBufferByte)frame.getRaster().getDataBuffer()).getData());
        }
    }
}
