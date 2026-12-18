// GPU-direct check for qcarcam_probe: AHardwareBuffer (R8G8B8, camera bytes are BGR) ->
// EGLImage -> sampled texture -> RGBA8 FBO -> glReadPixels, compared with the CPU view.
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <GLES2/gl2ext.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifndef EGL_NATIVE_BUFFER_ANDROID
#define EGL_NATIVE_BUFFER_ANDROID 0x3140
#endif

typedef EGLClientBuffer (*PFN_getNCB)(const void *);
static EGLDisplay dpy = EGL_NO_DISPLAY;
static EGLContext ctx;
static EGLSurface pb;
static GLuint prog, fbo, fbtex, vbo;
static GLuint texs[16];
static EGLImageKHR imgs[16];
static GLenum target;
static int gw, gh;
static PFNEGLCREATEIMAGEKHRPROC pCreateImage;
static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC pTargetTex;

static GLuint shader(GLenum t, const char *src) {
    GLuint s = glCreateShader(t);
    glShaderSource(s, 1, &src, NULL);
    glCompileShader(s);
    GLint ok; glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) { char l[512]; glGetShaderInfoLog(s, sizeof l, NULL, l); printf("gl: shader error: %s\n", l); }
    return s;
}

// external: 1 = GL_TEXTURE_EXTERNAL_OES, 0 = GL_TEXTURE_2D
int gl_init(void **ahbs, int n, int W, int H, int external) {
    gw = W; gh = H;
    target = external ? GL_TEXTURE_EXTERNAL_OES : GL_TEXTURE_2D;
    dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(dpy, NULL, NULL)) { printf("gl: eglInitialize 0x%x\n", eglGetError()); return -1; }
    printf("gl: EGL %s / %s\n", eglQueryString(dpy, EGL_VENDOR), eglQueryString(dpy, EGL_VERSION));
    EGLint ca[] = { EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
                    EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE };
    EGLConfig cfg; EGLint nc = 0;
    if (!eglChooseConfig(dpy, ca, &cfg, 1, &nc) || !nc) { printf("gl: no config\n"); return -1; }
    EGLint xa[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
    ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, xa);
    EGLint pa[] = { EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE };
    pb = eglCreatePbufferSurface(dpy, cfg, pa);
    if (!eglMakeCurrent(dpy, pb, pb, ctx)) { printf("gl: makeCurrent 0x%x\n", eglGetError()); return -1; }
    printf("gl: GL %s / %s\n", glGetString(GL_RENDERER), glGetString(GL_VERSION));

    PFN_getNCB getNCB = (PFN_getNCB)eglGetProcAddress("eglGetNativeClientBufferANDROID");
    pCreateImage = (PFNEGLCREATEIMAGEKHRPROC)eglGetProcAddress("eglCreateImageKHR");
    pTargetTex = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");
    if (!getNCB || !pCreateImage || !pTargetTex) { printf("gl: missing ext procs\n"); return -1; }

    glGenTextures(n, texs);
    for (int k = 0; k < n; k++) {
        EGLClientBuffer cb = getNCB(ahbs[k]);
        EGLint ia[] = { EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE };
        imgs[k] = pCreateImage(dpy, EGL_NO_CONTEXT, EGL_NATIVE_BUFFER_ANDROID, cb, ia);
        if (imgs[k] == EGL_NO_IMAGE_KHR) { printf("gl: eglCreateImageKHR[%d] failed 0x%x\n", k, eglGetError()); return -1; }
        glBindTexture(target, texs[k]);
        glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(target, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(target, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        pTargetTex(target, (GLeglImageOES)imgs[k]);
        GLenum e = glGetError();
        if (e) { printf("gl: glEGLImageTargetTexture2DOES[%d] (%s) error 0x%x\n", k, external ? "external" : "2D", e); return -1; }
    }
    printf("gl: %d EGLImages bound as %s\n", n, external ? "GL_TEXTURE_EXTERNAL_OES" : "GL_TEXTURE_2D");

    const char *vs = "attribute vec2 p; varying vec2 uv; void main(){ uv = p*0.5+0.5; uv.y = 1.0-uv.y; gl_Position = vec4(p,0,1); }";
    char fs[512];
    // Gralloc calls byte 0 "R"; the camera writes B there. Swizzle back to RGB.
    snprintf(fs, sizeof fs, "%sprecision mediump float; varying vec2 uv; uniform %s s;"
             "void main(){ vec4 t = texture2D(s, uv); gl_FragColor = vec4(t.b, t.g, t.r, 1.0); }",
             external ? "#extension GL_OES_EGL_image_external : require\n" : "",
             external ? "samplerExternalOES" : "sampler2D");
    prog = glCreateProgram();
    glAttachShader(prog, shader(GL_VERTEX_SHADER, vs));
    glAttachShader(prog, shader(GL_FRAGMENT_SHADER, fs));
    glBindAttribLocation(prog, 0, "p");
    glLinkProgram(prog);
    GLint ok; glGetProgramiv(prog, GL_LINK_STATUS, &ok);
    if (!ok) { printf("gl: link failed\n"); return -1; }
    glUseProgram(prog);

    glGenTextures(1, &fbtex);
    glBindTexture(GL_TEXTURE_2D, fbtex);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, NULL);
    glGenFramebuffers(1, &fbo);
    glBindFramebuffer(GL_FRAMEBUFFER, fbo);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, fbtex, 0);
    if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) { printf("gl: fbo incomplete\n"); return -1; }
    static const float q[] = { -1, -1, 1, -1, -1, 1, 1, 1 };
    glGenBuffers(1, &vbo);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof q, q, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, 0);
    glViewport(0, 0, W, H);
    return 0;
}

// Draws buffer k into the FBO. finish: wait for the GPU (the helper may only release the
// frame to the host after the GPU is done with it).
int gl_draw(int k, int finish) {
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(target, texs[k]);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    if (finish) glFinish();
    return glGetError();
}

// Reads the FBO back and compares it with the camera bytes (BGR, stride S).
// Returns the number of mismatching pixels (|diff| > tol on any channel) of the sampled set.
long gl_compare(const uint8_t *cpu, uint32_t S, const char *png_rgba_dump) {
    uint8_t *px = malloc((size_t)gw * gh * 4);
    glReadPixels(0, 0, gw, gh, GL_RGBA, GL_UNSIGNED_BYTE, px);
    long bad = 0, checked = 0; int maxd = 0;
    for (int y = 0; y < gh; y += 3) {
        // FBO row 0 is the bottom; the shader flipped uv.y, so FBO row r = image row (gh-1-r).
        const uint8_t *g = px + (size_t)(gh - 1 - y) * gw * 4;
        const uint8_t *c = cpu + (size_t)y * S;
        for (int x = 0; x < gw; x += 3) {
            int dr = abs(g[x * 4] - c[x * 3 + 2]), dg = abs(g[x * 4 + 1] - c[x * 3 + 1]), db = abs(g[x * 4 + 2] - c[x * 3]);
            int d = dr > dg ? dr : dg; d = d > db ? d : db;
            if (d > maxd) maxd = d;
            if (d > 2) bad++;
            checked++;
        }
    }
    printf("gl: compare %ld px checked, %ld differ by >2, max diff %d\n", checked, bad, maxd);
    if (png_rgba_dump) {
        FILE *f = fopen(png_rgba_dump, "wb");
        if (f) { fwrite(px, 1, (size_t)gw * gh * 4, f); fclose(f); printf("gl: FBO dumped %s (RGBA, bottom-up)\n", png_rgba_dump); }
    }
    free(px);
    return bad;
}
