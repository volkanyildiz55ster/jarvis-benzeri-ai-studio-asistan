/* ---------- Çekirdek: parçacıklardan oluşan WebGL gövde ---------- */
const Core = (() => {
  const cv = document.getElementById('core');
  const gl = cv.getContext('webgl', { antialias: false, alpha: true, premultipliedAlpha: true, powerPreference: 'high-performance' });
  const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const SHAPES = { idle: 0, listening: 1, thinking: 2, speaking: 3 };
  const st = { from: 0, to: 0, mix: 1, level: 0, target: 0, pulse: 9, boot: 0, col: [0, 0, 0], hot: [1, 1, 1], timer: 0, mx: 0, my: 0, rx: 0, ry: 0, bands: new Float32Array(16), dense: 1 };
  const api = {
    set(name) { const n = SHAPES[name]; if (n === st.to) return; st.from = st.to; st.to = n; st.mix = 0; },
    level(v) { st.target = Math.min(1, v); },
    bands(a) { for (let i = 0; i < 16; i++) st.bands[i] += ((a[i] || 0) - st.bands[i]) * .4; },
    pulse() { st.pulse = 0; }, boot() { st.boot = 0; booting = true; },
    timer(f) { st.timer = f; }, density(d) { st.dense = d; locked = true; }, colour() { readColours(); }
  };
  let locked = false, slow = 0, booting = false, goal = [0, 0, 0], goalHot = [1, 1, 1];
  const css = n => getComputedStyle(document.documentElement).getPropertyValue(n).trim();
  const rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16) / 255);
  function readColours() {
    const s = document.body.dataset.state;
    goal = rgb(css(s === 'thinking' ? '--gold' : '--arc')); goalHot = rgb(css('--ice'));
  }
  if (!gl) { document.body.classList.add('no-gl'); return api; }

  const sh = (t, src) => { const s = gl.createShader(t); gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(s)); return s; };
  const prog = (v, f) => { const p = gl.createProgram(); gl.attachShader(p, sh(gl.VERTEX_SHADER, v)); gl.attachShader(p, sh(gl.FRAGMENT_SHADER, f)); gl.linkProgram(p); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p)); const u = {}; const n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); for (let i = 0; i < n; i++) { const a = gl.getActiveUniform(p, i).name; u[a.replace('[0]', '')] = gl.getUniformLocation(p, a); } return { p, u }; };

  const dots = prog(`
    precision highp float;
    attribute vec4 a;                       // sıra(0-1), iki rastgele sayı, tür
    uniform vec2 uC,uV; uniform float uR,uT,uFrom,uTo,uMix,uL,uPulse,uBoot,uD; uniform vec2 uM; uniform float uB[16];
    varying float vA; varying float vH;
    const float PI=3.14159265;
    float wave(vec3 p,float t){return sin(p.x*3.1+t)*sin(p.y*2.7-t*.8)*sin(p.z*3.4+t*.6);}
    mat3 rx(float a){float s=sin(a),c=cos(a);return mat3(1.,0.,0.,0.,c,s,0.,-s,c);}
    mat3 ry(float a){float s=sin(a),c=cos(a);return mat3(c,0.,-s,0.,1.,0.,s,0.,c);}
    mat3 rz(float a){float s=sin(a),c=cos(a);return mat3(c,s,0.,-s,c,0.,0.,0.,1.);}
    float band(float x){float r=0.;for(int i=0;i<16;i++){r+=uB[i]*max(0.,1.-abs(x*15.-float(i)));}return r;}
    vec3 fib(float i){float y=1.-2.*i;float r=sqrt(max(0.,1.-y*y));float th=i*float(9000.)*2.39996;return vec3(cos(th)*r,y,sin(th)*r);}
    vec3 orbit(float k,float th){                // üç eksenli jiroskop halkası
      float g=floor(k*3.);float rad=1.22+g*.13;
      float seg=step(.16,fract(th/(2.*PI)*(3.+g*2.)));
      vec3 p=vec3(cos(th),(a.z-.5)*.035,sin(th))*mix(rad,rad*.985,1.-seg);
      p.xz*=1.+(a.z-.5)*.02;
      return rx(.5+g*1.1+uT*(.16+g*.05))*rz(g*.9+uT*.11)*p;
    }
    vec3 shape(float k){
      float t=uT; float ring=step(.5,a.w);
      if(k<.5){
        vec3 s=ry(t*.18)*fib(a.x); float n=wave(s*1.4,t*.9);
        s*=.86+n*.12+a.y*a.y*.05; if(a.y>.8)s*=.42+.25*a.z;
        return mix(s,orbit(a.y,a.x*2.*PI*37.),ring);
      }
      if(k<1.5){
        float r=.12+1.25*sqrt(a.x); r=mix(r,floor(r*13.)/13.+a.z*.012,.75);
        float th=a.y*2.*PI+t*.12*(1.5-r);
        float h=sin(r*13.+t*5.)*(.035+uL*.24)*exp(-r*.9);
        return rx(-.95)*vec3(cos(th)*r,h,sin(th)*r);
      }
      if(k<2.5){
        float u=a.x*2.*PI*2.+t*.55; float v=a.y*2.*PI;
        float q=1.5; float c=.72+.27*cos(q*u);
        vec3 p=vec3(c*cos(u),.36*sin(q*u),c*sin(u));
        float w=.035+.05*a.z+.03*sin(u*6.-t*6.);
        p+=vec3(cos(v)*cos(u),sin(v),cos(v)*sin(u))*w*(1.+ring*2.2);
        return rx(.55)*ry(t*.35)*p*1.12;
      }
      vec3 s=fib(a.x); float b=band(abs(s.y)); s=ry(t*.3)*s;
      s*=.60+b*.72+a.y*.05+wave(s*2.,t*2.)*.05;
      return mix(s,orbit(a.y,a.x*2.*PI*37.)*(1.+uL*.12),ring);
    }
    void main(){
      float d=clamp(uMix*1.7-a.y*.7,0.,1.); d=d*d*(3.-2.*d);
      vec3 p=mix(shape(uFrom),shape(uTo),d);
      p+=vec3(a.y-.5,a.z-.5,a.x-.5)*sin(d*PI)*.55;                 // biçim değişirken dağılma
      float b=clamp(uBoot*1.6-a.z*.6,0.,1.); b=1.-pow(1.-b,3.);
      vec3 far=normalize(vec3(a.y-.5,a.z-.5,fract(a.x*917.)-.5))*(3.+a.y*3.);
      p=mix(rz((1.-b)*2.5)*far,p,b);
      float len=length(p); float front=uPulse*2.6; p*=1.+.22*exp(-pow((len-front)*5.,2.))*exp(-uPulse*1.2);
      p=rx(uM.y)*ry(uM.x)*p;
      float per=3.4/(3.4-p.z);
      vec2 s=uC+p.xy*per*uR*vec2(1.,1.);
      gl_Position=vec4(s/uV*2.-1.,0.,1.);
      float z=clamp((p.z+1.4)/2.8,0.,1.);
      gl_PointSize=uD*(1.3+1.7*z+a.z*a.z*1.6)*(uR/uD/240.+.4);
      vA=(.13+.75*z*z)*b*(.5+.5*a.y); vH=clamp(z*z*a.z*1.3+uL*.35,0.,1.);
    }`, `
    precision mediump float; varying float vA; varying float vH; uniform vec3 uK,uH;
    void main(){float d=length(gl_PointCoord-.5);float s=smoothstep(.5,.08,d);gl_FragColor=vec4(mix(uK,uH,vH)*s*vA,0.);}`);

  const halo = prog(`attribute vec2 q;void main(){gl_Position=vec4(q,0.,1.);}`, `
    precision highp float; uniform vec2 uC; uniform float uR,uT,uL,uSec,uTimer,uBoot,uPulse; uniform vec3 uK,uH,uG;
    const float PI=3.14159265;
    void main(){
      vec2 p=(gl_FragCoord.xy-uC)/uR; float r=length(p); float an=atan(p.x,p.y)/(2.*PI); an=fract(an+1.);
      float px=1.3/uR; vec3 c=vec3(0.); float A=0.;
      float g=exp(-r*r*46.)*(.75+uL*.5)+exp(-r*r*5.)*(.26+uL*.34)+exp(-r*1.7)*.13*smoothstep(3.2,.8,r); c+=mix(uK,uH,exp(-r*r*40.)*.85)*g; A+=g;   // ışıma
      float an0=an; an=fract(an+.5/60.); float cell=fract(an*60.); float tick=smoothstep(.10,.06,abs(cell-.5)*1.); float id=floor(an*60.)/60.;
      float major=step(fract(id*12.+.001),.01); float inn=1.78-major*.045;                             // saniye çizgileri
      float lit=step(id,uSec); float grow=step(an,uBoot);
      float t=tick*smoothstep(inn-px,inn+px,r)*smoothstep(1.83+px,1.83-px,r)*(.16+.62*lit)*grow; c+=mix(uK,uH,lit*.5)*t; A+=t;
      float l=smoothstep(px*1.6,0.,abs(r-1.90))*(.20)*grow; c+=uK*l; A+=l;
      float tm=smoothstep(px*2.,px*.6,abs(r-1.90))*step(an0,uTimer)*.8; c+=uG*tm; A+=tm;                  // zamanlayıcı yayı
      float w=exp(-pow((r-uPulse*2.6)*9.,2.))*exp(-uPulse*2.2)*.5; c+=uH*w; A+=w;
      gl_FragColor=vec4(c*smoothstep(0.,.3,uBoot),0.);
    }`);

  const small = Math.min(innerWidth, innerHeight) < 600;
  const N = small ? 16000 : 40000, data = new Float32Array(N * 4);
  for (let i = 0; i < N; i++) { data[i * 4] = Math.random(); data[i * 4 + 1] = Math.random(); data[i * 4 + 2] = Math.random(); data[i * 4 + 3] = Math.random() < .27 ? 1 : 0; }
  const vb = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, vb); gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  const qb = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, qb); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE);

  let W = 0, H = 0, D = 1, cx = 0, cy = 0, R = 200;
  function fit() {
    D = Math.min(devicePixelRatio || 1, 2); W = cv.width = innerWidth * D; H = cv.height = innerHeight * D;
    const b = document.getElementById('stage').getBoundingClientRect();
    cx = (b.left + b.width / 2) * D; cy = H - (b.top + b.height / 2) * D; R = Math.min(b.width, b.height) * D / 2 / 1.98;
    gl.viewport(0, 0, W, H);
  }
  addEventListener('resize', fit); new ResizeObserver(fit).observe(document.getElementById('stage')); fit();
  addEventListener('pointermove', e => { st.mx = (e.clientX / innerWidth - .5) * .7; st.my = (e.clientY / innerHeight - .5) * .5; });
  cv.addEventListener('webglcontextlost', e => { e.preventDefault(); document.body.classList.add('no-gl'); dead = true; });
  let dead = false, last = performance.now(), T = 0;
  function frame(now) {
    if (dead) return; requestAnimationFrame(frame);
    if (document.hidden) { last = now; return; }
    const raw = now - last, dt = Math.min(.05, raw / 1000); last = now; slow = raw > 28 ? slow + 1 : Math.max(0, slow - 1); if (slow > 45 && !locked && st.dense > .3) { st.dense *= .75; slow = 0; }   // yavaş cihazda parçacığı azalt
    const rate = calm ? .15 : 1; T += dt * rate;
    st.mix = Math.min(1, st.mix + dt * (calm ? 9 : 1.15)); st.level += (st.target - st.level) * Math.min(1, dt * 14); st.pulse += dt;
    if (booting) st.boot = calm ? 1 : Math.min(1, st.boot + dt * .5);
    st.rx += (st.mx - st.rx) * dt * 3; st.ry += (st.my - st.ry) * dt * 3;
    for (let i = 0; i < 3; i++) { st.col[i] += (goal[i] - st.col[i]) * dt * 4; st.hot[i] += (goalHot[i] - st.hot[i]) * dt * 4; }
    gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.useProgram(halo.p); let u = halo.u; gl.bindBuffer(gl.ARRAY_BUFFER, qb); let l = gl.getAttribLocation(halo.p, 'q'); gl.enableVertexAttribArray(l); gl.vertexAttribPointer(l, 2, gl.FLOAT, false, 0, 0);
    gl.uniform2f(u.uC, cx, cy); gl.uniform1f(u.uR, R); gl.uniform1f(u.uL, st.level); gl.uniform1f(u.uSec, new Date().getSeconds() / 60); gl.uniform1f(u.uTimer, st.timer); gl.uniform1f(u.uBoot, st.boot); gl.uniform1f(u.uPulse, st.pulse);
    gl.uniform3fv(u.uK, st.col); gl.uniform3fv(u.uH, st.hot); gl.uniform3fv(u.uG, rgbGold); gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.useProgram(dots.p); u = dots.u; gl.bindBuffer(gl.ARRAY_BUFFER, vb); l = gl.getAttribLocation(dots.p, 'a'); gl.enableVertexAttribArray(l); gl.vertexAttribPointer(l, 4, gl.FLOAT, false, 0, 0);
    gl.uniform2f(u.uC, cx, cy); gl.uniform2f(u.uV, W, H); gl.uniform1f(u.uR, R); gl.uniform1f(u.uT, T); gl.uniform1f(u.uFrom, st.from); gl.uniform1f(u.uTo, st.to); gl.uniform1f(u.uMix, st.mix);
    gl.uniform1f(u.uL, st.level); gl.uniform1f(u.uPulse, st.pulse); gl.uniform1f(u.uBoot, st.boot); gl.uniform1f(u.uD, D); gl.uniform2f(u.uM, st.rx, st.ry); gl.uniform1fv(u.uB, st.bands);
    gl.uniform3fv(u.uK, st.col); gl.uniform3fv(u.uH, st.hot); gl.drawArrays(gl.POINTS, 0, Math.floor(N * st.dense));
  }
  const rgbGold = rgb('#ffb547');
  readColours(); requestAnimationFrame(frame);
  return api;
})();
