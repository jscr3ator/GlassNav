package dev.glassnav;

import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

/**
 * Capsule adaptation of Kyant0/AndroidLiquidGlass as used by KernelSU's
 * FloatingBottomBar (Apache 2.0, see assets/NOTICE.txt). Native controls
 * use a cropped layer. Compose supplies the artwork in the same texture.
 */
final class Lens {
    private static final String OPTICS = """
        uniform shader src;
        uniform float unit;
        uniform float corner;

        // Rounded rectangle SDF. Positive distance inside the rim.
        float3 rim(float2 q, float2 halfSize, float radius) {
            radius=min(radius,min(halfSize.x,halfSize.y));
            float2 d=abs(q)-halfSize+radius;
            q -= clamp(q,radius-halfSize,halfSize-radius);
            float dist = length(q);
            return float3(q/max(dist,.001),radius-dist-min(max(d.x,d.y),0.));
        }
        float bend(float inside, float height) {
            float f=clamp(1.-inside/max(height,.001),0.,1.);
            return 1.-sqrt(max(0.,1.-f*f));
        }
        """;
    private static final String DISPERSION = """
        half4 disperse(float2 at, float2 spread) {
            half4 center=src.eval(at);
            half3 rgb=center.rgb;
            if (dot(spread,spread)>.04) {
                half3 red=src.eval(at+spread).rgb;
                half3 orange=src.eval(at+spread*(2./3.)).rgb;
                half3 yellow=src.eval(at+spread/3.).rgb;
                half3 cyan=src.eval(at-spread/3.).rgb;
                half3 blue=src.eval(at-spread*(2./3.)).rgb;
                half3 purple=src.eval(at-spread).rgb;
                rgb=half3((2.*(red.r+orange.r+yellow.r)+purple.r)/7.,
                          (orange.g+2.*(yellow.g+rgb.g+cyan.g))/7.,
                          (cyan.b+blue.b+purple.b)/3.);
            }
            return half4(min(rgb,half3(center.a)),center.a);
        }
        """;
    private static final String SURFACE = OPTICS + """
        uniform float2 extent;

        half3 surface(half3 c,float shade) {
            float value=dot(c,half3(.213,.715,.072));
            // Keep about 37% of the light backdrop's contrast. Protect dark
            // labels on a black feed and white glyphs over bright content.
            float3 vibrant=mix(float3(value),float3(c),1.32);
            float3 light=mix(vibrant,float3(.95),.63)+.46*max(0.,.24-value);
            float3 dark=mix(vibrant,float3(.21),.34+.39*smoothstep(.25,.72,value));
            return half3(clamp(mix(light,dark,shade),0.,1.));
        }
        // Shallow return just inside the curved edge. No light across the face.
        half3 bevel(half3 rgb,float3 edge) {
            float d=edge.z/unit;
            if (d>=3.) return rgb;
            float axis=dot(edge.xy,float2(.68,-.73));
            float shine=axis*axis*(1.-smoothstep(.0,2.2,d));
            return mix(rgb,half3(1.),.15*shine);
        }
        """;
    private static final String PANEL = SURFACE + """
        uniform float night;
        uniform float fade;
        uniform float2 middle;
        uniform float aspect;
        half4 main(float2 p) {
            float3 edge=rim((p-middle)*float2(aspect,1.),extent,corner);
            float h=min(24.*unit,extent.y);
            // Clip in the panel pass. No changing stencil or path mask
            // is needed when the host stretches or the elevated lens moves.
            if (edge.z<=-.5) return half4(0.);
            half3 rgb=surface(src.eval(p-edge.xy*(h*bend(edge.z,h))).rgb,night);
            return half4(bevel(rgb,edge),1.)
                    *mix(clamp(edge.z+.5,0.,1.),smoothstep(0.,3.*unit,edge.z),fade);
        }
        """;
    // Light concentrates in two opposing arcs on the curved lip. The focal
    // point moves with the spring and leaves the flat middle clear for text.
    private static final String LIGHT = """
        uniform float flow;
        uniform float pressure;
        // Bend passing artwork inside the rim. The displacement vanishes at
        // both boundaries and its slope stays below one to avoid a folded glyph.
        float2 curveInk(float3 edge) {
            float t=clamp(edge.z/(10.*unit),0.,1.);
            return edge.xy*float2(7.,2.)*(unit*t*(1.-t)*pressure*min(1.,3.*abs(flow)));
        }
        float reflection(float2 q, float3 edge) {
            float2 focus=q-float2(.46*flow,-.22);
            float glow=.048*max(0.,1.-dot(focus,focus));
            float d=max(0.,edge.z)/unit;
            if (d>=6.) return pressure*glow;
            float2 n=edge.xy+.32*q;
            float2 dir=float2(.58+.84*flow,.82-.38*flow);
            float a=dot(n,dir);
            float facing=clamp(a*a/max(.01,dot(n,n)*dot(dir,dir)),0.,1.);
            float shine=1.-smoothstep(.15,1.55,d);
            float band=1.-smoothstep(.0,5.5,d);
            return pressure*(glow+(.13+.53*facing*facing)*shine+.14*band*facing);
        }
        """;
    private static final String COMPOSE = SURFACE + DISPERSION + LIGHT + """
        uniform float2 size;
        uniform float strip;
        uniform float direct;
        uniform float captionLift;
        uniform float2 selection;
        uniform float marked;

        uniform float4 bubble;
        uniform float bubbleCorner;
        uniform float strength;
        uniform float surround;
        // Continue the page color under the capsule so it floats instead of
        // sitting on the app's own bar strip. Only for bars with no feed behind.
        half4 around(float2 local,float distance) {
            if (surround<.5 || local.y<0. || local.y>=size.y) return half4(0.);
            float y=strip*(1.-local.y/size.y);
            half3 c=src.eval(float2(local.x,clamp(y,1.,strip-1.))).rgb;
            // Let a pale capsule lift off a pale page without an opaque outline.
            float depth=min(4.*unit,max(0.,size.y*.5-extent.y));
            float occlusion=.085*smoothstep(-max(1.,depth),0.,distance)*min(1.,depth/(2.*unit));
            return half4(c*(1.-occlusion),1.)*.54;
        }
        half4 main(float2 p) {
            float2 local=p-float2(0.,strip);
            float2 q=local-bubble.xy;
            bool nearLens=abs(q.x)<=bubble.z+.5 && abs(q.y)<=bubble.w+.5;
            if ((!nearLens || pressure<=.008) && (local.y<0. || local.y>=size.y)) return half4(0.);
            float3 edge=rim(local-size*.5,extent,corner);
            float outer=edge.z;
            float h=min(24.*unit,extent.y);
            // The foreground bends much less than the backdrop.
            float2 art=local;
            float2 spread=float2(0.);
            float shadow=0., light=0.;
            float coverage=clamp(edge.z+.5,0.,1.);
            float3 lens=float3(0.,0.,-1.);
            if (nearLens) lens=rim(q,bubble.zw,bubbleCorner);
            if (pressure>.008) {
                if (lens.z>-.5) {
                    light=reflection(q/bubble.zw,lens);
                    art-=curveInk(lens);
                    coverage=max(coverage,clamp(lens.z+.5,0.,1.)*min(1.,3.*pressure));
                    float height=unit*strength*10.*pressure;
                    if (lens.z<height) {
                        float2 g=lens.xy+q/max(length(q),.01);
                        float2 delta=-1.4*height*bend(lens.z,height)*g/max(length(g),.01);
                        spread=delta*(.5*q.x*q.y/(bubble.z*bubble.w));
                        q+=delta;
                    }
                    shadow=.045*pressure*(1.-smoothstep(0.,5.*unit*pressure,lens.z));
                    local=float2(bubble.x,size.y*.5)+q/(1.+.2*pressure*strength);
                    edge=rim(local-size*.5,extent,corner);
                }
                float aligned=1.-smoothstep(0.,selection.y*.67,abs(bubble.x-selection.x));
                float2 center=float2(selection.x,size.y*.5);
                float inSlot=1.-smoothstep(selection.y-unit,selection.y+unit,abs(art.x-selection.x));
                float zoom=1.+.2*pressure*strength*aligned*inSlot;
                art.y-=(bubble.y-center.y)*aligned*inSlot*pressure;
                art=center+(art-center)/zoom;
            }
            if (coverage<=0.) return around(local,outer);
            float2 at=local-edge.xy*(h*bend(edge.z,h));
            // Use the full filtered patch. Stretching one scanline carries
            // individual letters through the entire height of the glass.
            float y=at.y*strip/size.y;
            if (direct<.5) y=strip-y;
            float2 uv=float2(at.x,clamp(y,1.,strip-1.));
            if (direct>.5) spread.y*=strip/size.y;
            // A reserved row samples just the page edge, with no detail behind
            // the icons. Save spectral sampling for true underlays.
            half3 sampleColor;
            if (direct>.5) sampleColor=disperse(uv,spread).rgb;
            else sampleColor=src.eval(uv).rgb;
            // Remove space from the gap between icon and caption, translating
            // the entire text baseline by a whole number of texture pixels.
            art.y+=captionLift*smoothstep(.65,.705,art.y/size.y);
            float2 glyph=clamp(art,float2(.5),size-.5)+float2(0.,strip);
            half3 base=src.eval(float2(2.,glyph.y)).rgb;
            half3 pixel=src.eval(glyph).rgb;
            half3 delta=pixel-base;
            float shade=1.-smoothstep(.34,.64,dot(base,half3(.213,.715,.072)));
            // Keep pale captions legible when artwork fills the entire backdrop.
            sampleColor=mix(sampleColor,base,shade*(direct>.5 ? .35 : .26));
            float ink=captionLift>0. && direct<.5 ? smoothstep(.0006,.015,dot(delta,delta))
                                                 : smoothstep(.038,.235,dot(delta,delta));
            // Some Material 3 themes draw a contrasting 56 x 32 dp capsule
            // behind a light glyph. Verify its flat sides and clear margin
            // before separating the glyph from that fill instead of the bar.
            float2 relative=art-float2(marked,28.*unit);
            if (abs(size.y-80.*unit)<unit && abs(relative.x)<30.*unit && abs(relative.y)<18.*unit) {
                float2 origin=float2(marked,strip+28.*unit);
                half3 key=src.eval(origin-float2(19.*unit,0.)).rgb;
                // Ordinary tabs have no contrasting fill. Avoid two extra
                // texture reads on the common path.
                if (dot(key-base,key-base)>.24 &&
                    distance(key,src.eval(origin+float2(19.*unit,0.)).rgb)<.03162 &&
                    distance(base,src.eval(origin-float2(0.,19.*unit)).rgb)<.07746) {
                    if (max(abs(relative.x),abs(relative.y))<13.*unit) {
                        ink=smoothstep(.018,.21,dot(pixel-key,pixel-key));
                        pixel=mix(key,pixel,smoothstep(.025,.19,dot(delta,delta)));
                    } else {
                        // Preserve badges whose color differs from the fill.
                        half3 axis=key-base;
                        half3 residue=delta-axis*clamp(dot(delta,axis)/dot(axis,axis),0.,1.);
                        ink*=smoothstep(.003,.04,dot(residue,residue));
                    }
                }
            }
            if (art.y<0. || art.y>=size.y) ink=0.;
            half3 glassColor=mix(bevel(surface(sampleColor,shade),edge)*(1.-shadow),half3(1.),light);
            // The app's ink tells us which theme the row uses. Keep the
            // selection behind that ink, including badges and colored labels.
            if (selection.x>=0. && lens.z>-.5) {
                float tint=mix(.075,.106,shade)*clamp(lens.z+.5,0.,1.)*(1.-pressure);
                glassColor=mix(glassColor,half3(shade),tint);
            }
            half4 glass=half4(mix(glassColor,pixel,ink),1.)*coverage;
            if (coverage>=1. || surround<.5) return glass;
            return glass+around(p-float2(0.,strip),outer)*(1.-coverage);
        }
        """;

    // The same native shader clips the lifted artwork and the raised
    // backdrop. This lets the renderer reuse its compiled pipeline on drag.
    private static final String LIFT = OPTICS + DISPERSION + LIGHT + """
        uniform float2 size;
        uniform float artwork;
        half4 main(float2 p) {
            float2 halfSize=size*.5;
            float2 q=p-halfSize;
            float3 edge=rim(q,halfSize,corner);
            // Use the same distance field for pixel coverage and refraction.
            if (edge.z<=-.5) return half4(0.);
            float coverage=clamp(edge.z+.5,0.,1.);
            float height=unit*10.*pressure;
            if (artwork>.5) return src.eval(p-curveInk(edge))*coverage;
            float light=reflection(q/halfSize,edge);
            float2 at=p-q*(.09*pressure);
            half4 sampleColor;
            if (edge.z<height) {
                float2 g=edge.xy+q/max(length(q),.01);
                float2 delta=-14.*unit*pressure*bend(edge.z,height)*g/max(length(g),.01);
                at+=delta;
                float2 spread=delta*(.5*q.x*q.y/(halfSize.x*halfSize.y));
                sampleColor=disperse(at,spread);
                // A lifted lip transmits some backdrop at its real position.
                // Keep refraction at the rim without a dark band around it.
                float lip=pressure*(1.-smoothstep(0.,height,edge.z));
                sampleColor=mix(sampleColor,src.eval(p),.54*lip);
                sampleColor.rgb*=1.-.04*lip;
            } else {
                sampleColor=src.eval(at);
            }
            return mix(sampleColor,half4(1.),light)*coverage;
        }
        """;

    // Some canvas controls draw a 64 x 32 dp selection and the icon in
    // one display list. Match the opaque flat sides and empty margins before
    // removing that color. Keep contrasting glyphs, badges and press feedback.
    private static final String TAB = """
        uniform shader src;
        uniform float2 center;
        uniform float dp;
        half4 main(float2 p) {
            half4 c=src.eval(p);
            float2 q=abs((p-center)/dp);
            if (q.x>33. || q.y>17. || c.a<.002) return c;
            float2 side=float2(22.*dp,0.);
            half4 key=src.eval(center-side);
            if (key.a<.98 || distance(key,src.eval(center+side))>.035 ||
                src.eval(center-float2(35.*dp,0.)).a>.30 ||
                src.eval(center+float2(35.*dp,0.)).a>.30) return c;
            float delta=length(c.rgb-key.rgb*c.a);
            return c*smoothstep(.022,.18,delta);
        }
        """;

    static RenderEffect separateTab(float width,float dp) {
        RuntimeShader shader=new RuntimeShader(TAB);
        shader.setFloatUniform("center",width*.5f,24*dp);
        shader.setFloatUniform("dp",dp);
        return RenderEffect.createRuntimeShaderEffect(shader,"src");
    }

    private final RuntimeShader base,lift,art;
    private final float sx,sy,liftUnit;
    final float resolution;
    private final RenderEffect blur;
    RenderEffect panel, inner;
    private RenderEffect ink;
    private int lastWidth,lastHeight;
    private float lastPressure,lastCorner,lastFlow,artWidth,artHeight,artCorner,artBend;
    private RenderEffect current;

    Lens(int w,int h,float sx,float sy,Highlights edges,boolean dark,int top,boolean direct,boolean surround,Detector.Target target) {
        this.sx=sx; this.sy=sy;
        resolution=Math.min(1f,1.8f/edges.dp);
        liftUnit=resolution*edges.dp;
        base=new RuntimeShader(top>0 ? COMPOSE : PANEL);
        base.setFloatUniform("unit",edges.dp*sy);
        if (top>0) {
            blur=null;
            lift=null;
            art=null;
            base.setFloatUniform("extent",edges.panel.width()*sx*.5f,edges.panel.height()*sy*.5f);
            base.setFloatUniform("corner",edges.panelCorner*sy);
            base.setFloatUniform("size",w,h);
            base.setFloatUniform("strip",top);
            float height=target.area.height()/edges.dp;
            boolean compact=target.centers.length==4 && height>=47 && height<=51
                    && (target.musicRow || target.host.getContext().getPackageName().equals("com.reddit.frontpage"));
            base.setFloatUniform("captionLift",compact ? Math.round(2.25f*edges.dp*sy) : 0);
            base.setFloatUniform("strength",edges.lensScale);
            base.setFloatUniform("direct",direct ? 1 : 0);
            base.setFloatUniform("surround",surround ? 1 : 0);
            inner=panel=focus(-w,1,edges.bubble,0,-w,0);
        } else {
            art=new RuntimeShader(LIFT);
            art.setFloatUniform("artwork",1);
            art.setFloatUniform("unit",edges.dp);
            art.setFloatUniform("flow",1);
            base.setFloatUniform("night",dark ? 1 : 0);
            // Keep the round rect isotropic despite integer texture dimensions.
            base.setFloatUniform("aspect",sy/sx);
            float radius=Math.max(1f,(direct ? 4 : 9)*edges.dp*sy);
            blur=RenderEffect.createBlurEffect(radius,radius,direct ? Shader.TileMode.CLAMP : Shader.TileMode.MIRROR);
            lift=new RuntimeShader(LIFT);
            lift.setFloatUniform("artwork",0);
            refit(edges);
        }
    }

    // Native RenderEffects snapshot uniforms. Reuse the shaders and blur on a late fit.
    void refit(Highlights edges) {
        base.setFloatUniform("extent",edges.panel.width()*sy*.5f,edges.panel.height()*sy*.5f);
        base.setFloatUniform("corner",edges.panelCorner*sy);
        base.setFloatUniform("middle",edges.panel.centerX()*sx,edges.panel.centerY()*sy);
        base.setFloatUniform("fade",0);
        panel=RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(base,"src"),blur);
        base.setFloatUniform("fade",1);
        inner=RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(base,"src"),blur);
        lift.setFloatUniform("unit",liftUnit);
        current=null;
    }

    RenderEffect focus(float center,float halfWidth,android.graphics.RectF bubble,float pressure,float marked,float flow) {
        base.setFloatUniform("marked",marked*sx);
        float rx=bubble.width()*sx*.5f,ry=bubble.height()*sy*.5f;
        base.setFloatUniform("bubble",bubble.centerX()*sx,bubble.centerY()*sy,rx,ry);
        base.setFloatUniform("bubbleCorner",Math.min(rx,ry));
        base.setFloatUniform("pressure",pressure);
        base.setFloatUniform("flow",flow);
        base.setFloatUniform("selection",center*sx,halfWidth*sx);
        return RenderEffect.createRuntimeShaderEffect(base,"src");
    }

    RenderEffect clip(float w,float h,float corner,float bend) {
        if (artWidth!=w || artHeight!=h || artCorner!=corner || artBend!=bend) {
            artWidth=w;
            artHeight=h;
            artCorner=corner;
            artBend=bend;
            art.setFloatUniform("pressure",bend);
            art.setFloatUniform("size",w,h);
            art.setFloatUniform("corner",corner);
            ink=RenderEffect.createRuntimeShaderEffect(art,"src");
        }
        return ink;
    }

    RenderEffect raised(int w,int h,float pressure,float corner,float flow) {
        if (w==lastWidth && h==lastHeight && pressure==lastPressure && corner==lastCorner && flow==lastFlow && current!=null) return current;
        lift.setFloatUniform("size",w*resolution,h*resolution);
        lift.setFloatUniform("corner",corner*resolution);
        lift.setFloatUniform("pressure",pressure);
        lift.setFloatUniform("flow",flow);
        lastFlow=flow;
        current=RenderEffect.createRuntimeShaderEffect(lift,"src");
        lastWidth=w;
        lastHeight=h;
        lastPressure=pressure;
        lastCorner=corner;
        return current;
    }
}
