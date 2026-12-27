#version 330
#extension GL_ARB_separate_shader_objects : require
#include <tempest:common.glsl>
uniform sampler2D Scene;
uniform sampler2D Cloud;

float bolt(vec3 rd,float depth){
    vec2 b=strike();
    vec2 n=normalize(origin.xz-b+vec2(.001));
    float t=dot(b-origin.xz,n)/min(-.0001,dot(rd.xz,n));
    if(t<0.||t>depth+.25)return 0.;
    vec3 p=origin+rd*t;
    if(p.y< -13.||p.y>98.)return 0.;
    float x=dot(p.xz-b,vec2(-n.y,n.x));
    float k=floor(T/4.2)*8.;
    float y=p.y;
    float j=14.*(noise(vec2(y*.058,k))-.5)+4.*(noise(vec2(y*.42,k))-.5)+1.4*(noise(vec2(y*1.5,k))-.5);
    float d=abs(x-j);
    float l=exp(-d*7.)*3.+exp(-d*1.2)*.83+exp(-d*.18)*.26;
    for(int i=0;i<4;i++){
        float h=19.+float(i)*12.-y;
        if(h>0. && h<19.){
            float branch=x-j+h*(mod(float(i),2.)-.5)*1.45+(noise(vec2(y*.73,k+6.))-.5)*min(h,6.);
            l+=exp(-abs(branch)*6.)*(1.-h/19.);
        }
    }
    return l*(1.-smoothstep(53.,87.,y));
}
float streak(vec2 uv,float seed,float aspect){
    vec2 id=floor(uv);
    vec2 v=fract(uv);
    float h=hash(id+seed);
    float x=abs(v.x-.10-h*.80);
    float u=hash(id.yx+seed+47.);
    v.y+=(u-.5)*.34;
    return (1.-smoothstep(.0,aspect,x))*(1.-smoothstep(0.,.13+u*.22,abs(v.y-.5)))*step(.65,u);
}
// Intersect the view ray with three rotating shells, then tumble chipped earth in each cell.
float chips(vec3 rd,float depth){
    float hit=0.;
    for(int i=0;i<3;i++){
        float layer=float(i);
        float radius=9.+layer*5.;
        float b=dot(origin.xz,rd.xz),a=dot(rd.xz,rd.xz);
        float det=b*b-a*(dot(origin.xz,origin.xz)-radius*radius);
        if(det<=0.)continue;
        float t=(-b-sqrt(det))/max(.0001,a);
        if(t<=0. || t>depth)continue;
        vec3 p=origin+t*rd;
        if(p.y< -3. || p.y>46.)continue;
        float angle=atan(p.z,p.x)+T*(1.3-layer*.24);
        vec2 grid=vec2(angle*(12.+layer*3.)/3.14159,(p.y-T*(4.-layer*.6))*.29);
        grid.x+=sin(grid.y*2.+layer)*.34;
        vec2 id=floor(grid);
        float h=hash(id+layer);
        vec2 v=fract(grid)-.5+vec2(.18*sin(h*80.+T),.19*cos(h*24.+T*2.));
        float rot=T*(h*10.+2.)+id.y;
        v=mat2(cos(rot),-sin(rot),sin(rot),cos(rot))*v;
        float shape=max(abs(v.x),abs(v.y)*1.63);
        float chip=(1.-smoothstep(.024+h*.073,.056+h*.073,shape))*step(.32,h);
        hit=max(hit,chip*(1.-smoothstep(9.,39.,p.y+layer*4.)));
    }
    return hit;
}
vec3 surge(vec3 col,vec3 rd,float depth){
    float surface=Water.y;
    float t=(surface-origin.y)/rd.y;
    if(origin.y<surface && length(origin.xz)<Water.x){
        float waterDepth=rd.y>0.?min(depth,t):depth;
        return mix(col*vec3(.52,.85,.9),vec3(.035,.22,.24),1.-exp(-waterDepth*.109));
    }
    if(t<=0. || t>depth+2. || rd.y>=0.)return col;
    vec2 p=origin.xz+rd.xz*t;
    float edge=Water.x-length(p);
    if(edge<0.)return col;
    vec2 flow=p-vec2(T*2.2,T*.74);
    float wave=fbm(flow*vec2(.19,.39)+T*.26);
    t+=(wave-.5)*.7/rd.y;
    if(t>depth)return col;
    float fresnel=pow(1.-abs(rd.y),4.);
    vec2 q=p+vec2(wave*1.5,-T*.29);
    float ripple=fbm(q*vec2(.76,2.4));
    float crest=smoothstep(.66,.9,ripple);
    vec3 w=mix(vec3(.038,.203,.222),vec3(.32,.56,.61),wave*.66+ripple*.19);
    w=mix(w,vec3(.71,.8,.88),fresnel*(.71+ripple*.31));
    float foam=(1.-smoothstep(0.,1.9,depth-t))*smoothstep(.14,.63,wave+ripple-.38);
    w+=vec3(.77,.89,.92)*(.78*foam+crest*.32+smoothstep(.72,.89,wave*.5+ripple*.65)*.23);
    return mix(col,w,smoothstep(0.,3.,edge)*(.48+.52*(1.-exp(-.5*(depth-t)))));
}
void main(){
    vec3 scene=clamp(texture(Scene,texCoord).rgb,vec3(.0),vec3(1.));
    vec4 cloud=texture(Cloud,texCoord);
    float depth;
    vec3 rd=ray(depth);
    int mode=int(Event.x);
    vec2 uv=(texCoord-.5)*vec2(Size.x/Size.y,1.);
    vec3 col=scene;
    if(mode==4){
        col=surge(col,rd,depth);
    }else if(mode==3){
        col=col*vec3(1.,.83,.67)*(1.-cloud.a)+cloud.rgb;
        float grit=0.;
        for(int i=0;i<4;i++){
            float s=1.+float(i)*.68;
            vec2 p=uv.yx*vec2(367.,37.)/s;
            p.x+=sin(uv.x*9.+T*2.)*1.8-uv.x*23.;
            p.y-=T*(6.+s*2.6);
            p.y+=hash(vec2(floor(p.x),s))*6.;
            grit+=streak(p,s,.27)*smoothstep(1.,8.,depth)*.135;
        }
        col+=vec3(1.,.77,.45)*grit*Water.z;
        col+=dustTint()*(fbm(vec2(uv.x*3.-T*1.4,uv.y*11.+sin(uv.x*5.+T)))-.5)*.24*Water.z;
    }else{
        float f=mode==2?flash():0.;
        float haze=1.-exp(-depth*(mode==2?.010:.005));
        col=scene*vec3(.56,.67,.74);
        col=mix(col,vec3(.37,.47,.55)+vec3(.21,.18,.12)*sat(-rd.x),haze*.87);
        col=col*(1.-cloud.a)+cloud.rgb;
        col+=vec3(.09,.044,.012)*pow(sat(1.-abs(rd.y)*4.),4.)*haze*(.55-rd.x*.44);
        if(mode==2){
            float l=bolt(rd,depth);
            col+=vec3(.57,.73,1.)*(l*min(1.,f*3.3)+f*.14);
        }
        if(mode==1)col=mix(col,vec3(.083,.066,.053),chips(rd,depth)*.91);
        float rain=0.;
        for(int i=0;i<4;i++){
            float s=1.+float(i)*.68;
            vec2 p=uv*vec2(370.,32.)/s;
            p.x+=uv.y*(118.+9.*sin(T*1.6))/s;
            p.y+=T*(10.+s*1.8);
            p.y+=hash(vec2(floor(p.x),s))*7.;
            rain+=streak(p,s,.23)*smoothstep(1.,6.*s,depth);
        }
        col+=vec3(.67,.79,.93)*rain*Water.z*(mode==2?.17:.026);
    }
    fragColor=vec4(mix(scene,col,smoothstep(.0,.92,strength)),1.);
}
