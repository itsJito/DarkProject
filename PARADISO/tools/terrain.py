"""PARADISO · Shadow · Map 3.3
Build the single terrain shared by Astratto's renderer and contact queries.

A 2 m working surface carries the long wavelengths, erosion and material
fields. The final 1 m TIN samples are cut against the unrounded water register.
Coordinates in the working arrays are engine X/Z, north at the top.
"""
import gzip
import json
import math
import struct
import time

import register
from register import GAME, SOURCE, QA, geometry, require
import numpy as np
import scipy.ndimage as nd
from PIL import Image
from shapely import Polygon, contains_xy

F = np.float32
X0, Z0 = -2048.5, -1792.5
W, D = 4096, 3584
STEP = 2
SZ = (D//STEP+1, W//STEP+1)
X, Z = np.meshgrid(np.arange(SZ[1], dtype=F)*STEP+X0, np.arange(SZ[0], dtype=F)*STEP+Z0)
design = json.loads((SOURCE/"relief.json").read_text(encoding="utf8"))
start = time.perf_counter()


def stage(message):
    print("%6.2fs" % (time.perf_counter()-start), message, flush=True)


def sat(x):
    return np.clip(x, 0, 1)


def s(a, b, x):
    t = sat((x-a)/(b-a))
    return t*t*(3-2*t)


def mix(a, b, t):
    return a+(b-a)*t


def blur(a, meters):
    return nd.gaussian_filter(a, meters/STEP, mode="nearest", truncate=3)


def value(seed, x, z, wavelength, order=3):
    # Unwrapped anchored noise. The same sample survives a change of tile size.
    lattice = np.random.default_rng(design["seed"]+seed)
    extent = int(math.ceil(5200/wavelength))+14
    grid = lattice.standard_normal((extent, extent), dtype=F)
    return nd.map_coordinates(grid, [(z+2600)/wavelength+6, (x+2600)/wavelength+6],
                              order=order, mode="reflect")


def coast_distance(x, z, ring):
    """Signed metres, positive inland. Exact segments, including the concave corner."""
    best = np.full(x.shape, 1e12, dtype=F)
    for (a,b), (u,v) in zip(ring, ring[1:]):
        dx, dz = float(u-a), float(v-b)
        ex, ez = x-float(a), z-float(b)
        t = sat((ex*dx + ez*dz)/(dx*dx + dz*dz))
        np.minimum(best, (ex-t*dx)**2 + (ez-t*dz)**2, out=best)
    np.sqrt(best, out=best)
    best[~contains_xy(Polygon(ring), x, z)] *= -1
    return best


def lake_distance(x, z, ring):
    """Distance to the original 512-segment rim. Test adjacent edges near the rim."""
    inside = contains_xy(Polygon(ring), x, z)
    d = nd.distance_transform_edt(~inside).astype(F)*STEP
    d -= nd.distance_transform_edt(inside).astype(F)*STEP
    for (a,b), (u,v) in zip(ring, ring[1:]):
        dx, dz = u-a, v-b
        sl = bounds(x, z, a, b, u, v, 12)
        ex, ez = x[sl]-float(a), z[sl]-float(b)
        f = sat((ex*float(dx)+ez*float(dz))/float(dx*dx+dz*dz))
        dist = np.hypot(ex-float(dx)*f, ez-float(dz)*f)
        d[sl] = np.minimum(np.abs(d[sl]), dist)*np.where(inside[sl], F(-1), F(1))
    return d


def bounds(x, z, a, b, u, v, margin):
    dx = float(x[0,1]-x[0,0])
    ix, iz = float(x[0,0]), float(z[0,0])
    def span(start, end, corner):
        lo = int(math.floor((min(start, end)-corner-margin)/dx))
        hi = int(math.ceil((max(start, end)-corner+margin)/dx))+1
        return slice(max(0, lo), max(0, hi))
    return span(b,v,iz), span(a,u,ix)


def channel(x,z,water,margin):
    """Mitered channel, with the nearest station and cross-bank distances."""
    points = water["points"]
    profile = water["profile"]
    reach = np.full_like(x, 1e5)
    level = np.zeros_like(x)
    bed = np.zeros_like(x)
    for i, ((a,b),(u,v)) in enumerate(zip(points,points[1:])):
        sl = bounds(x,z,a,b,u,v,margin)
        xe, ze = x[sl]-float(a), z[sl]-float(b)
        dx, dz = float(u-a), float(v-b)
        t = (xe*dx + ze*dz)/(dx*dx+dz*dz)
        k = sat(t)
        d = np.hypot(xe-k*dx, ze-k*dz)
        if i == 0 and water["profile"][0][0]!=65:
            d = np.where(t < 0, np.maximum(d,-t*math.hypot(dx,dz)+water["width"]*.5-.54), d)
        if i == len(points)-2 and water["kind"] == "canal":
            d = np.where(t > 1, np.maximum(d,(t-1)*math.hypot(dx,dz)+water["width"]*.5), d)
        keep = d < reach[sl]
        np.copyto(reach[sl],d,where=keep)
        for j, field in enumerate((level, bed)):
            np.copyto(field[sl],mix(profile[i][j],profile[i+1][j],k),where=keep)
    return reach-water["width"]*.5, level, bed


def erosion(h, rate):
    """Integrate distributed drainage down eight slope-weighted neighbours.

    Dilation at four scales keeps the erosion from picking out grid directions.
    Sediment flares out as the grade eases at the foot of each cut.
    """
    dz, dx = np.gradient(blur(h, 4), STEP)
    steep = np.hypot(dx, dz)
    q = np.ones_like(h)
    offsets = [(1,0), (-1,0), (0,1), (0,-1), (1,1), (1,-1), (-1,1), (-1,-1)]
    total = np.full_like(h, .0005)
    flux = []
    for y,x in offsets:
        f = np.maximum(0, -(dx*x+dz*y)/math.hypot(x,y))**4
        total += f
        flux.append(f)
    for f in flux:
        f /= total
    for _ in range(56):
        incoming = np.ones_like(h)
        for f,offset in zip(flux,offsets):
            incoming += np.roll(q*f,offset,(0,1))
        q = incoming
    drainage = s(1, 5.5, np.log1p(q))
    cuts = (drainage*.35 + blur(drainage,2.4)*.41 + blur(drainage,6)*.24)
    cut = rate*cuts*s(.025,.47,steep)
    return h-cut + .34*blur(cut,7), cuts


def city_relief(h, dem, cover, cities, coast):
    """Extend the survey's grades onto the new urban shoulders.

    Keep the original developed land and building samples (classes 9, 14)
    as elevation controls. In newly reserved districts the allowed relief
    increases with distance from the nearest control. Retain the underlying
    terrain wherever it already fits that range. Blend through the foothills
    without grading individual roads or introducing an artificial flat pad.
    """
    urban = np.zeros_like(h)
    strand = np.zeros_like(h)
    for key, city in cities.items():
        p = city["points"]
        # The bounding box is only a search window. The influence follows
        # the district union, including Route 1 and the cut corners.
        view = bounds(X,Z,*p.min(axis=0),*p.max(axis=0),348)
        x,z = X[view],Z[view]
        edge = coast_distance(x,z,p)
        for hole in city["shape"].interiors:
            np.minimum(edge,-coast_distance(x,z,np.asarray(hole.coords)),out=edge)
        urban[view] = np.maximum(urban[view],s(-135,12,edge))
        j = np.rint((z+2557.5)/5).astype(int)
        i = np.rint((x+2557.5)/5).astype(int)
        codes = cover[j,i]
        core = ((codes == 9) | (codes == 14)) & (edge > 0)
        require(core.any(), key+" survey control")
        distance,nearest = nd.distance_transform_edt(~core, sampling=STEP, return_indices=True)
        center = dem[j,i][tuple(nearest)]
        room = distance.astype(F)*design["city_shoulder_grade"]
        grade = blur(np.clip(h[view],center-room,center+room),27)
        if key == "PC":
            # Only Paradise City reaches the water. Carry the coastal strand
            # gently into the city instead of generating cliffs on Coral Mile.
            beach = s(-110,0,edge)
            strand[view] = beach
            shore = np.maximum(0,coast[view])
            ramp = 9*(1-np.exp(-design["beach_slope"]*shore/9))
            grade = mix(grade,ramp,beach*s(164,40,shore))
        h[view] = mix(h[view],grade,s(-255,0,edge))
    return urban,strand


def design_surface(geo):
    dem = np.asarray(Image.open(SOURCE/"terrain_5m_conditioned.tif"))
    cover = np.asarray(Image.open(SOURCE/"land_use_5m.tif"))
    ip, jp = np.unravel_index(dem.argmax(),dem.shape)
    peak = (-2557.5+int(jp)*5,-2557.5+int(ip)*5)
    stage("Resolve coast, lake and survey")
    coast = coast_distance(X,Z,geo["PD"]["points"])
    lake = lake_distance(X,Z,geo["Great Lake"]["points"])
    survey = [(Z+2557.5)/5,(X+2557.5)/5]
    # In the 5 m survey several river cuts are one sample wide and stand up to
    # 70 m above their neighbours. Reconstruct their wider catchments below.
    valid = (dem > -900) & (cover != 13)
    valid &= ~nd.binary_dilation(cover == 13, iterations=3)
    filled = dem[tuple(nd.distance_transform_edt(~valid,return_distances=False,return_indices=True))]
    h = nd.map_coordinates(filled,survey,order=3)
    shore_rock = nd.map_coordinates((cover==7).astype(F),survey,order=1)
    shore_rock = s(.04,.48,blur(shore_rock,22))
    # Smooth sudden elevation changes left by footprint conditioning.
    h = mix(blur(h,12), blur(h,49), .83*s(2,19,np.abs(h-blur(h,40))))
    h = mix(blur(h,20),blur(h,48),.75*s(60,225,h)*s(300,40,lake))
    # The river valleys need shoulders, including where a registered water
    # level sits above the lowland to either side. Project a smooth, tapering
    # influence along each profile, then cut the actual bank at 1 m below.
    stage("Condition uplands and alluvial fans")
    near = np.full_like(h, 1e4)
    for water in (w for w in geo.values() if w["kind"]=="river"):
        d, level, _ = channel(X,Z,water,440)
        d = np.maximum(d,0)
        near = np.minimum(near, d)
        weight = s(375,0,d)
        center = blur(weight*level,23)/np.maximum(blur(weight,23),.0001)
        center = mix(level,center,s(8,60,d))
        delta = center - h
        # Shoulder of an upland catchment, or a branching valley with a
        # broader floor where the specified river is below its surroundings.
        high = s(-32,8,delta)
        reach = mix(157,264,high)+np.clip(np.abs(delta)*1.05,0,100)
        valley = center + 2.5 + d*mix(.24,.085,high)
        h = mix(h, valley, s(reach,0,d)*s(0,110,coast))
    h = blur(h, 15)
    stage("Reconcile the conditioned survey with Map 3.3 district unions")
    cities = {key: g for key, g in geo.items() if g["kind"]=="city"}
    urban,strand = city_relief(h,dem,cover,cities,coast)
    stage("Sculpt ridgelines, gullies, cliffs and dune systems")
    r = np.hypot(X-peak[0],Z-peak[1])
    scale = np.minimum(1,r/215)
    wx = X + 28*value(2,X,Z,195) + 7.8*value(4,X,Z,65) + 2.9*value(6,X,Z,23)
    wz = Z + 27*value(3,X,Z,195) + 7.4*value(5,X,Z,65) + 2.8*value(7,X,Z,23)
    angle = np.arctan2(wz-peak[1],wx-peak[0])
    warp = value(8,wx,wz,105)
    # Intersect joint sets with persistent, radially incised spurs.
    ribs = np.abs(np.sin(8*angle+.0031*r+warp*.44))
    fingers = np.abs(np.sin(17*angle+.006*r+warp*.91+1.2))
    ridge = np.clip(.82-np.abs(value(10,wx,wz,150)), -1.12,.82)
    ridge2 = np.clip(.67-np.abs(value(11,wx,wz,65)), -1,.67)
    flat = value(14,wx,wz,150)
    medium = value(15,wx,wz,48)
    rough = value(17,wx,wz,19)
    micro = value(18,X,Z,7.4)
    up = s(35,210,h)
    mountain = s(120,420,h)
    broken = s(-.7,.63,value(20,wx,wz,116))
    intensity = (1-.91*urban)*(.55+.61*broken)
    relief = mix(design["lowland_relief_m"], design["foothill_relief_m"],up)
    relief = mix(relief,design["summit_relief_m"], mountain)*intensity
    hills = .62*flat + .32*medium + .11*rough + .029*micro
    crags = .92*ridge + .46*ridge2 + .18*rough + .04*micro
    h += (mix(hills,crags,up)*relief - design["summit_gully_depth_m"]*mountain*
          (1.18*(1-ribs)**1.35+.51*(1-fingers)**1.8)*scale)*s(0,55,coast)
    # Cliff faces break along beds gently dipping across the cone. The amplitudes
    # fall to zero under the strand, along the summit crest and on low plains.
    bed = .095*wx + .036*wz + h + 1.9*rough
    ledge = np.tanh(1.35*np.sin(.24*bed+.97*medium+rough))+.24*np.sin(.87*bed+warp)
    h += ledge*(.25+.58*broken)*up*(1-urban)
    # Broken lowland knolls beneath the humid and dry uplands.
    h += (.82*medium+1.24*flat+.36*rough)*s(3,43,h)*(1-urban)*s(235,68,h)*2.65
    h = mix(h,blur(h,3.2),.47*up)
    h = np.maximum(h,.12)
    stage("Route runoff and redeposit")
    h, flow = erosion(h, design["ridge_erosion_m"]*intensity*(.24+up))
    # Guarantee a unique 480 m crest at the highest source sample. Blend
    # toward it with a compact falloff instead of clipping a flat cap.
    crest = 480 - r*(.234+.09*(1-ribs)+.024*rough)
    h = mix(h,crest,s(136,0,r))
    cap = 480 - np.minimum(r*.22,52)+np.minimum(1,r*.011)*(4*rough+3*ridge2)
    h = np.minimum(h,cap)-8*np.log1p(np.exp(-np.abs(h-cap)/8))*s(0,75,r)
    h = np.minimum(480,h)
    h[r==0] = 480
    # Cliff / strand masks follow the source classifications. A nonuniform
    # backshore and scalloped bars leave the mean sea-level vector untouched.
    cliff = np.maximum(shore_rock, s(.05,1.32,flat+.42*medium)*s(-330,870,Z*-1)*.65)
    cliff = np.maximum(cliff,.87*s(.64,1.65,flat+.69*medium+.32*rough)*s(102,16,coast))
    cliff = np.maximum(shore_rock,cliff*(1-urban))*s(122,55,coast)
    terrace = 7 + 12*sat(.55+.28*flat) + 5.2*medium + 1.9*rough
    ledges = s(3,14+5*sat(flat),coast)*np.maximum(3,terrace)
    h += cliff*ledges*s(132,27,coast)
    dunes = np.sin(coast*.41+1.51*medium+.75*rough+.02*X)*.41 + .81*rough + .18*micro
    foreshore = coast*design["beach_slope"] + dunes*s(2,33,coast)*(1-.78*urban)
    width = mix(mix(85,21,cliff),26,urban*(1-strand))
    h = mix(foreshore,np.maximum(h,1.2+coast*.018),s(2,width,coast))
    h = np.where(coast>0,np.maximum(h,coast*.023),h)
    # Lake datum. Give the water a continuous shallow shelf and follow the
    # inherited bathymetry further down, over the full 0.6 square kilometres.
    bath = nd.map_coordinates(np.maximum(0,dem),survey,order=1)
    bottom = mix(65+.089*lake, np.minimum(bath,63.5), s(-12,-37,lake))
    rim = 65 + .136*lake + (.44*rough+.112*micro)*s(4,19,lake)
    rim += s(1,11,lake)*s(55,15,lake)*s(.05,1.35,rough+.46*medium)*(3.4+.4*micro)
    wall = 65 + np.maximum(2.6, h-65)
    width = np.clip(62 + (wall-65)*.88 + 13*flat + 8*medium,46,245)
    wall = mix(rim,wall,s(4,width,lake))
    h = mix(h, wall, s(216,52,lake))
    h = np.where(lake<0, bottom, h)
    # Do not generate an exposed seabed at a terrain tile boundary.
    depth = design["shelf_slope"]*coast
    reef = (.47*rough+.75*medium+.7*flat)*s(-8,-42,coast)
    h = np.where(coast<0, np.minimum(depth*.51,depth+reef), h)
    h = np.maximum(-69,h)
    return h, coast, lake, near, urban, cliff, flow, rough, flat, micro, peak


def cut(h, x, z, coast, lake, urban, geo):
    """Work at 1 m, never round control points to grid addresses."""
    fine = value(45,x,z,3.7,order=1)
    detail = value(46,x,z,1.8,order=1)
    h += (.074*fine+.034*detail)*s(1,12,coast)*s(1,12,lake)*s(480,463,h)*(1-.7*urban)
    h += (.17*fine+.062*detail)*s(139,340,h)*s(480,453,h)
    # Linear crossing at the zero contour, including the half-metre grid offset.
    h = mix(h,coast*design["beach_slope"],s(3.8,1.15,np.abs(coast)))
    h = mix(h,65 + lake*.13,s(3.9,1.25,np.abs(lake)))
    wet = np.zeros_like(x)
    for river in (w for w in geo.values() if w["kind"] in ("river","canal")):
        p = river["points"]
        canal = river["kind"] == "canal"
        radius = 34 if canal else 126
        view = bounds(x,z,*p.min(axis=0),*p.max(axis=0),radius)
        if h[view].size == 0:
            continue
        d, water, bed = channel(x[view],z[view],river,radius+2)
        bank = np.maximum(0,d)
        w = river["width"]
        # Keep the waterline at the design width. The transverse profile is
        # straight across its intersection so a TIN cannot steal channel width.
        slope = .57 if canal else max(design["channel_bank_m"], 3.6/w)
        depth = water-bed
        floor = water+np.maximum(-depth,slope*d)
        cutbank = mix(floor,water+(.85 if canal else .86)+(.032 if canal else .175)*bank,
                      s(1.1,4,bank))
        if not canal:
            # Low gravel shelves between steeper rocky bluffs. Vary the
            # shoulders independently on opposing banks outside the wet edge.
            shelf = value(217,x[view],z[view],24,1)
            cutbank += s(1.3,6,bank)*np.clip(shelf,-1,1)*(.44+.082*bank)
            cutbank += (.13*fine[view]+.055*detail[view])*s(1.2,7,bank)
        # Near bends, soften the outside of the valley independently of steep
        # longitudinal grades. Keep a dry, rising bank on both sides.
        blend = s(22 if canal else 54,0,bank)
        if not canal:
            cutbank = mix(cutbank,nd.gaussian_filter(cutbank,5),s(4,20,bank))
        m = np.minimum(lake[view],coast[view])
        contact = s(0,14,m)
        influence = blend*mix(contact,1,s(3.5,0,bank))
        if not canal:
            # Hairline channels cut into a wider, knuckled ravine. Increase
            # rock exposure behind the registered bank, never move its edge.
            qx=x[view]; qz=z[view]
            joint=value(115,qx,qz,15,1)+.65*value(116,qx,qz,6,1)+.33*fine[view]
            cutbank += s(1.15,6,bank)*s(33,9,bank)*s(-.5,1.39,joint)*(1.35+1.8*s(64,160,water))
        h[view] = mix(h[view],cutbank,influence)
        wet[view] = np.maximum(wet[view],s(w*.68+.9,0,d))
    return np.clip(h,-72,480),wet


def refine(fields, geo):
    h, coast, lake = fields[:3]
    # Precompute the spline coefficients once, then operate in horizontal
    # strips with halos. No tile-local erosion or boundary averaging.
    result = np.empty((D+1,W+1),dtype=np.uint16)
    wet = np.zeros(SZ,dtype=F)
    coefficients = nd.spline_filter(h,order=3,output=F)
    for row in range(0,D,256):
        left, right = max(row-20,0),min(row+256+21,D+1)
        x, z = np.meshgrid(np.arange(W+1,dtype=F)+X0, np.arange(left,right,dtype=F)+Z0)
        grid = [(z-Z0)/STEP,(x-X0)/STEP]
        height = nd.map_coordinates(coefficients,grid,order=3,prefilter=False)
        c = nd.map_coordinates(coast,grid,order=1)
        l = nd.map_coordinates(lake,grid,order=1)
        part, river = cut(height,x,z,c,l,nd.map_coordinates(fields[4],grid,order=1),geo)
        a = row-left
        result[row:row+257] = np.rint((part[a:a+257]+80)*100).astype(np.uint16)
        wet[row//2:row//2+129] = river[a:a+257:2,::2]
    return result,wet


def materials(height, wet, fields):
    h = height[::2,::2].astype(F)*.01 - 80
    _, coast, lake, near, urban, cliff, flow, rough, flat, micro, peak = fields
    dz, dx = np.gradient(h,STEP)
    slope = np.hypot(dx,dz)
    relief = h-blur(h,8)
    # Sky occlusion at the mouths of gullies, foot of scarps and under blades
    # of split basalt. Sample the horizon rather than baking a sun direction.
    horizon = np.zeros_like(h)
    for ax,az in ((1,0),(0,1),(-1,0),(0,-1),(1,1),(-1,1),(-1,-1),(1,-1)):
        rim = np.zeros_like(h)
        for k in (2,5,13,29,63):
            pitch = (np.roll(h,(k*az,k*ax),(0,1))-h)/(STEP*k*math.hypot(ax,az))
            np.maximum(rim,pitch,out=rim)
        horizon += rim/np.sqrt(1+rim**2)
    ao = np.clip(1-.094*horizon + .041*np.minimum(relief,0),.52,1)
    # Macro material weights follow wind exposure, catchment and ground form.
    # They are continuous across county borders and city envelopes.
    moist = np.maximum(wet,.92*s(28,0,lake))
    valley = s(35,0,near)
    windward = s(-1335,170,X+155*flat+47*rough)
    tropic = s(180,1250,Z+88*flat)
    drought = (1-windward)*(.96-.17*tropic) + .4*s(-550,-1250,Z)
    dry = sat(drought+.134*flat+.048*rough+.047*micro-.23*flow-.63*moist-.27*valley)
    rock = s(.31,.91,slope+.129*rough+.084*micro+.10*flat)
    crown = s(318,449,h+16*rough+8*micro)
    rock = np.maximum(rock,sat(crown*.92-.10*flow+.037*micro))
    rock = np.maximum(rock,cliff*.84*s(1,14,coast))
    rock = np.maximum(rock,s(.01,.95,wet)*(.54+.14*rough))
    rock = np.maximum(rock,s(.16,.91,rough*.33+flat*.42+.28*micro)*s(27,3,lake)*.94)
    strand = 43+26*flat+13*rough+6*micro+29*tropic
    sand = s(np.maximum(11,strand),3,coast)*(1-s(.14,.41,slope))*(1-cliff*.8)
    sand = np.maximum(sand, s(np.maximum(3,18+10*flat+8*rough),0,lake)*(.81+.12*rough))
    sand = np.maximum(sand, wet*(.45+.09*rough))*(1-rock*.79)
    sand = mix(sand,.82,s(0,-11,coast))
    # Tinted scree on the shoulders of the cone, mineral stains on the dry
    # side, darker deposits along flow lines. No light direction in albedo.
    patch = value(50,X+9*rough,Z+10*flat,92)
    band = value(53,X+9*rough,Z+18*patch,214)
    frost = sat(.45+.28*patch+.16*flat+.14*rough)
    vitality = sat(.46+.18*patch+.10*rough+.13*flow+.07*tropic+.07*micro+.38*moist+.16*band+.20*valley)
    tint = np.empty((*h.shape,4),dtype=np.uint8)
    for i,(meadow,jungle,prairie,clay,basalt,tuff,beach) in enumerate(zip(
            (149,159,82), (32,87,55), (198,151,80), (144,80,53),
            (64,63,67), (162,138,113), (233,207,165))):
        green = mix(meadow,jungle,vitality)
        gold = mix(prairie,clay,sat(.3*rough+.33*frost+.26*flow))
        grass = mix(green,gold,dry)
        stone = mix(basalt,tuff,sat(.22+frost*.45+.29*dry-.13*crown+.13*rough))
        rgb = mix(mix(grass,stone,rock),beach,sand)
        rgb *= (1-.12*moist-.16*s(4,.02,coast))*(.97+.029*micro+.042*flat+.026*rough+.049*band)
        rgb *= 1-.19*s(15,4,np.abs(near))*(1-sand*.46)
        tint[:,:,i] = np.clip(rgb,0,255)
    tint[:,:,3] = ao*255
    props = np.clip(np.stack([rock,sand,dry,moist],axis=-1)*255,0,255).astype(np.uint8)
    # Linear interpolation in the GPU preserves this two-channel fixed-point
    # distance. The other two channels carry the mean bathymetry and shelf tint.
    aux = np.empty_like(props)
    signed = np.clip(np.rint(32768-coast*64),0,65535).astype(np.uint16)
    aux[:,:,0], aux[:,:,1] = signed>>8, signed&255
    aux[:,:,2] = np.clip(-h*9.5,0,255)
    aux[:,:,3] = np.clip(130+rough*33+micro*14+flat*36,0,255)
    return tint, props, aux


def save(height, fields, wet, geo):
    stage("Compute horizon occlusion, shore field and surface pigments")
    textures = materials(height,wet,fields)
    require(height.max()==56000 and np.sum(height==56000)==1, "unique summit")
    iz,ix = np.unravel_index(height.argmax(),height.shape)
    require((ix+X0,iz+Z0)==fields[-1], "summit moved")
    path = GAME/"terrain.pdt"
    stage("Pack little-endian 1 m elevation and 2 m material fields")
    with gzip.GzipFile(path,"wb",compresslevel=5,mtime=0) as f:
        f.write(struct.pack("<4siii2f","PDT1".encode(),W,D,STEP,X0,Z0))
        f.write(height.astype("<u2",copy=False).tobytes())
        for data in textures:
            f.write(data.tobytes())
    dz,dx = np.gradient(height.astype(F)*.01)
    slopes = np.degrees(np.arctan(np.hypot(dz,dx)))
    land = (fields[1]>0)&(fields[2]>0)&(wet<.95)
    slope = slopes[::2,::2][land]
    report = dict(build=register.BUILD, version=register.VERSION, author="Shadow", source_step_m=5, spacing_m=1, vertex_count=int(height.size),
                  axes="X=E, Y=H, Z=-N", origin_XZ=[X0,Z0], quantization_m=.01, bytes=path.stat().st_size,
                  peak_ENH_m=[float(ix+X0),float(-iz-Z0),int(height.max())*.01-80],
                  terrain_degrees_percentiles=dict(zip(("50","90","95","99","100"),
                      np.round(np.percentile(slope,[50,90,95,99,100]),3))),
                  land_above_40_degrees_pct=round(100*float(np.mean(slope>40)),3))
    (QA/"terrain.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf8")
    stage(str(report))


def build():
    geo = geometry()
    fields = design_surface(geo)
    stage("Sample 1 m vertices against water controls")
    height, wet = refine(fields,geo)
    save(height,fields,wet,geo)


if __name__ == "__main__":
    register.build()
    build()
