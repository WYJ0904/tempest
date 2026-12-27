uniform sampler2D Depth;
layout(std140) uniform Atmosphere {
    mat4 Unproject;
    vec4 Eye;
    vec4 Event;
    vec4 Water;
    vec4 Size;
};
layout(location=0) in vec2 texCoord;
layout(location=0) out vec4 fragColor;
#define T Eye.w
#define strength Event.y
#define origin Eye.xyz

float sat(float x){return clamp(x,0.,1.);}
float hash(vec2 p){
    vec3 a=fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 p){
    vec2 i=floor(p),u=fract(p);
    u=u*u*(3.-2.*u);
    return mix(mix(hash(i),hash(i+vec2(1,0)),u.x),mix(hash(i+vec2(0,1)),hash(i+1.),u.x),u.y);
}
float fbm(vec2 p){
    mat2 r=mat2(1.61,1.21,-1.21,1.61);
    float v=.52*noise(p);
    p=r*p+8.;v+=.26*noise(p);
    p=r*p+7.;v+=.14*noise(p);
    return v+.08*noise(r*p);
}
vec3 ray(out float depth){
    float d=texture(Depth,texCoord).r;
    #ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    d=d*2.-1.;
    #endif
    vec4 v=Unproject*vec4(texCoord*2.-1.,d,1.);
    depth=min(450.,length(v.xyz)/max(.00001,abs(v.w)));
    return normalize(v.xyz);
}
float flash(){
    float t=mod(T,4.2);
    return (exp(-t*6.)+.6*exp(-abs(t-.22)*26.))*Water.w;
}
vec2 strike(){
    float n=floor(T/4.2);
    return vec2(72.*hash(vec2(n,52.))-36.,hash(vec2(7.,n))*48.-18.);
}
vec3 dustTint(){
    return mix(vec3(.68,.54,.395),vec3(.98,.525,.178),sat((Event.w-.35)*.72));
}
