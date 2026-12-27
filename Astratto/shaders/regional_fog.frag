#version 450 core
#include "include/cloud_field.glsl"
in vec2 vUV;
layout(location=0) out vec4 oFog; // integrated radiance, transmittance
uniform sampler2D uDepth;
uniform mat4 uInvPV;
uniform vec3 uCam,uSunDir,uSunCol,uSkyHorizon,uSkyZenith,uCloudLit,uCloudDark;
uniform float uSeaLevel,uLightning,uDay,uFrame;
uniform int uTier;

// A horizontal ray may be wholly inside or wholly outside a slab. The near end
// is clipped at the camera, the far end at opaque geometry, from either side.
vec2 interval(float dy,float bottom,float top,float limit) {
    if (abs(dy)<1.e-6)
        return vec2(0.,uCam.y>bottom && uCam.y<top ? limit : 0.);
    vec2 edges=(vec2(bottom,top)-uCam.y)/dy;
    return vec2(max(0.,min(edges.x,edges.y)),min(limit,max(edges.x,edges.y)));
}

void scatter(inout vec4 medium,vec3 light,float thickness) {
    float trans=exp2(-1.442695*thickness);
    medium.rgb+=medium.a*(1.-trans)*light;
    medium.a*=trans;
}

// Fog settles in hollows, and distant rain curtains start beneath the same
// wet cells as the drops. The field continues working when no drop is near the eye.
vec4 air(vec3 dir,float limit,float jitter,float forward) {
    vec4 result=vec4(0.,0.,0.,1.);
    vec2 bounds=interval(dir.y,uSeaLevel-8.,uClimatePeak*1.33,limit);
    if (bounds.y<=bounds.x) return result;
    int n=uTier<1 ? 4 : uTier<3 ? 7 : 10;
    float ds=(bounds.y-bounds.x)/float(n);
    float horizontal=length(dir.xz);
    vec3 clearLight=mix(uSkyHorizon,vec3(.3,.5,.71)*uDay,.32)+uSunCol*.076*forward;
    vec3 mistLight=mix(uSkyHorizon,uCloudLit,.29)+uSunCol*.06*forward;
    for (int i=0;i<n;i++) {
        float t=bounds.x+(float(i)+jitter)*ds;
        vec3 p=uCam+dir*t;
        vec2 uv=climateUV(p.xz);
        vec4 local=textureLod(uClimateMap,uv,0.);
        vec4 terrain=textureLod(uClimateTerrain,uv,0.);
        float h=max(0.,p.y-terrain.r*uClimatePeak);
        float haze=.000153*horizontal*exp(-max(0.,p.y)*.0021);
        float mist=local.b*local.b*(.00125+.0027*exp(-h*.018))*exp(-h*.007);
        float rain=local.g*(.00043+.00031*terrain.b)*exp(-max(0.,p.y-.9*uClimatePeak)*.026);
        if (mist+rain>.000022) {
            vec3 q=vec3((p.xz-uClimateDrift*.125)/1536.,p.y/260.);
            // The wind blows a curtain of rain sideways as it falls. Drift must
            // tile at 16384 m, the point where the Java clock wraps its offset.
            if (regionalSky()) q=vec3((p.xz+vec2(.43,-.14)*p.y-uClimateDrift*.375)/1024.,p.y/2500.);
            vec3 cell=textureLod(uCloudNoise,q,0.).rgb;
            mist*=.63+.85*cell.g;
            rain*=.45+1.1*cell.r;
            if (regionalSky()) {
                rain*=.29+1.85*smoothstep(.36,.69,cell.r+.32*(cell.b-.5));
                mist*=1.-.43*local.g;
                // Up on the ridge we were looking through the same water twice.
                // Let the cloud march take over from the falling rain at its base.
                float inDeck=terrain.b*smoothstep(.48,.90,p.y/uClimatePeak);
                rain*=1.-.81*inDeck;
                mist*=1.-.66*inDeck;
            }
        }
        float k=haze+mist+rain;
        vec3 light=mix(clearLight,mistLight,(mist+rain)/max(k,1.e-6));
        if (regionalSky()) {
            float shaft=skyTransmission(p,uSunDir);
            light*=mix(vec3(1.),vec3(.46,.65,.88),local.g*(1.-.6*shaft));
            light*=mix(vec3(1.),vec3(.48,.65,.83),terrain.b*(1.-shaft));
            light+=uSunCol*(.035+.22*forward)*shaft*(1.-terrain.b)*uDay;
            // Leave a little reflected skylight in the curtains after the
            // return stroke. Otherwise the far slope goes black with the bolt.
            light+=mix(uSkyZenith,uSkyHorizon,.28)*terrain.b*(.20+.50*forward);
            light+=uLightning*vec3(.15,.19,.32)*terrain.b;
        }
        scatter(result,light,k*ds);
        if (result.a<.014) break;
    }
    return result;
}

vec4 clouds(vec3 dir,vec2 span,float jitter,float forward) {
    vec4 result=vec4(0.,0.,0.,1.);
    float extent=span.y-span.x;
    int budget=uTier<=0 ? 17 : uTier==1 ? 24 : uTier==2 ? 36 : 50;
    int n=clamp(int(ceil(extent/13.)),4,budget);
    float inv=1./float(n);
    float ds=extent*inv;
    float grazing=1.-abs(dir.y);
    float strength=.25+.75*uDay;
    for (int i=0;i<n;i++) {
        float f=(float(i)+jitter)*inv;
        // Spend more samples close to the eye on long grazing paths.
        float skew=.73*grazing*smoothstep(390.,3400.,extent);
        float t=span.x+extent*f*(1.-skew+skew*f);
        float stepLength=ds*(1.-skew+2.*skew*f);
        vec3 p=uCam+dir*t;
        vec2 uv=climateUV(p.xz);
        vec4 local=textureLod(uClimateMap,uv,0.);
        vec4 terrain=textureLod(uClimateTerrain,uv,0.);
        float height;
        float shape=coarseCloud(p,local,terrain.g,height);
        if (shape<-.105 && stepLength<55.) { i++; continue; }
        if (shape<=0.) continue;
        float density=fineCloud(p,shape,height,t);
        if (density<=.001) continue;

        float sun=skyTransmission(p,uSunDir);
        // A short light probe recovers fine rim shading over the coarser optical-depth cache.
        if (uTier>=1 && t<4650.) {
            float neighbourHeight;
            float next=coarseCloud(p+uSunDir*42.,local,terrain.g,neighbourHeight);
            sun*=1.-.48*smoothstep(.02,.20,next);
        }
        float wet=local.g;
        float overhead=smoothstep(.12,.72,height);
        float diffusion=(.16+.32*overhead)*(1.-.48*wet);
        float shade=clamp(diffusion+(.82-.19*wet)*sun,0.,1.);
        vec3 dark=uCloudDark*(.64+.16*overhead)*(1.-.31*wet);
        vec3 bright=uCloudLit*(1.15+.24*overhead)*(1.-.18*wet);
        vec3 light=mix(dark,bright,shade);
        if (regionalSky()) {
            float rim=sun*(1.-.81*density)*(.13+.70*forward);
            light*=mix(vec3(1.),vec3(.43,.61,.89),wet*(1.-shade));
            light*=mix(vec3(1.),vec3(.32,.48,.74),terrain.b*(1.-sun)*(1.-overhead));
            light+=uSunCol*rim*strength*(1.-wet);
            // The last light over Biscayne Bay catches the edge of the rain
            // while the belly of the cloud still picks up blue from the water.
            float broken=1.-density*.72;
            float twilight=smoothstep(-.10,.05,uSunDir.y)*(1.-smoothstep(.13,.42,uSunDir.y));
            vec3 bounce=mix(uSkyZenith,vec3(.25,.44,.72)*uDay,.67);
            light+=bounce*terrain.b*(.12+.33*broken+.17*overhead);
            light+=uCloudLit*twilight*broken*(.13+.66*forward)*(.18+.82*sun);
        }
        light+=uSunCol*(.038+.23*forward)*sun*strength*(1.-.58*density);
        float flash=.25+terrain.b*1.42;
        if (regionalSky()) flash*=.36+.54*overhead+.28*(1.-density);
        light+=vec3(.68,.81,1.)*uLightning*flash;
        // Preserve atmospheric depth over a long path and taper gently at the horizon.
        light=mix(light,uSkyHorizon,.68*smoothstep(600.,8750.,t));
        float extinction=density*(.011+.005*wet)*(1.-smoothstep(6100.,9600.,t));
        if (regionalSky()) {
            // Let the ragged scud under the main deck break up in the wind.
            // The upper core should still swallow the far side of the island.
            // A shelf hangs much lower where moist air runs up the hills.
            // Over the flats leave room to see the separate curtains below it.
            float ceiling=1.10-.32*terrain.g;
            float scud=terrain.b*(1.-smoothstep(ceiling,ceiling+.28,p.y/uClimatePeak));
            extinction*=mix(1.,(.044+.18*terrain.g)*(.32+.68*density),scud);
        }
        scatter(result,light,extinction*stepLength);
        if (result.a<.015) break;
    }
    return result;
}

void main() {
    float depth=textureLod(uDepth,vUV,0.).r;
    vec4 h=uInvPV*vec4(vUV*2.-1.,depth*2.-1.,1.);
    vec3 ray=h.xyz/h.w-uCam;
    float lengthToSurface=max(.001,length(ray));
    vec3 dir=ray/lengthToSurface;
    // open sky has no far wall: a town that only draws 400 m still gets its clouds
    float limit=depth>=1. ? 9600. : min(9600.,lengthToSurface);
    if (dir.y<-.0001 && uCam.y>uSeaLevel) limit=min(limit,(uSeaLevel-uCam.y)/dir.y);
    float noise=fract(52.9829189*fract(dot(gl_FragCoord.xy,vec2(.06711056,.00583715))));
    float jitter=.17+.66*fract(noise+uFrame*.61803399);
    float forward=pow(max(dot(dir,uSunDir),0.),5.);
    vec2 span=interval(dir.y,cloudBottom*uClimatePeak,cloudTop*uClimatePeak,limit);
    vec4 airLight=air(dir,limit,jitter,forward);
    if (span.y<=span.x) { oFog=airLight; return; }
    // At ridge height we're inside the storm. The next few metres of cloud
    // still catch the flash even when there's no seeing the end of the bay.
    // Culling those metres only above the horizon drew a ruler across the sky.
    bool opaque=airLight.a<.015 && dir.y>0.;
    if (opaque && (!regionalSky() || uCam.y<=.47*uClimatePeak ||
            textureLod(uClimateTerrain,climateUV(uCam.xz),0.).b<=0.)) {
        oFog=airLight;
        return;
    }
    vec4 deck=clouds(dir,span,jitter,forward);
    float weight=smoothstep(.47,1.17,uCam.y/uClimatePeak);
    oFog=vec4(mix(airLight.rgb+airLight.a*deck.rgb,deck.rgb+deck.a*airLight.rgb,weight),
              airLight.a*deck.a);
}
