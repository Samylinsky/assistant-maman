// Pont entre Java et une vraie carte graphique logicielle (Mesa, ou ANGLE + SwiftShader comme le navigateur)
#include <jni.h>
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
typedef unsigned int GLenum, GLuint, GLbitfield; typedef int GLint, GLsizei; typedef float GLfloat; typedef unsigned char GLboolean; typedef void *EGLDisplay, *EGLConfig, *EGLContext, *EGLSurface; typedef int32_t EGLint;
static void *E, *G;
static void* g(const char* n){ void* p = G ? dlsym(G,n) : 0; if(!p && E){ void*(*gp)(const char*) = dlsym(E,"eglGetProcAddress"); p = gp ? gp(n) : 0; } if(!p){ fprintf(stderr,"fonction absente %s\n",n); exit(3);} return p; }
#define F(ret,nom,args) static ret (*p_##nom) args; 
#define L(nom) p_##nom = g(#nom)
F(void,glActiveTexture,(GLenum)) F(void,glAttachShader,(GLuint,GLuint)) F(void,glBindAttribLocation,(GLuint,GLuint,const char*)) F(void,glBindBuffer,(GLenum,GLuint)) F(void,glBindFramebuffer,(GLenum,GLuint)) F(void,glBindTexture,(GLenum,GLuint))
F(void,glBlendFuncSeparate,(GLenum,GLenum,GLenum,GLenum)) F(void,glBufferData,(GLenum,long,const void*,GLenum)) F(GLenum,glCheckFramebufferStatus,(GLenum)) F(void,glClear,(GLbitfield)) F(void,glCompileShader,(GLuint)) F(GLuint,glCreateProgram,(void)) F(GLuint,glCreateShader,(GLenum))
F(void,glDeleteProgram,(GLuint)) F(void,glDeleteShader,(GLuint)) F(void,glDeleteTextures,(GLsizei,const GLuint*)) F(void,glDisable,(GLenum)) F(void,glDisableVertexAttribArray,(GLuint)) F(void,glDrawArrays,(GLenum,GLint,GLsizei)) F(void,glEnable,(GLenum)) F(void,glEnableVertexAttribArray,(GLuint))
F(void,glFinish,(void)) F(void,glFramebufferTexture2D,(GLenum,GLenum,GLenum,GLuint,GLint)) F(void,glGenBuffers,(GLsizei,GLuint*)) F(void,glGenFramebuffers,(GLsizei,GLuint*)) F(void,glGenTextures,(GLsizei,GLuint*)) F(void,glGenerateMipmap,(GLenum)) F(GLenum,glGetError,(void))
F(void,glGetProgramInfoLog,(GLuint,GLsizei,GLsizei*,char*)) F(void,glGetProgramiv,(GLuint,GLenum,GLint*)) F(void,glGetShaderInfoLog,(GLuint,GLsizei,GLsizei*,char*)) F(void,glGetShaderiv,(GLuint,GLenum,GLint*)) F(const unsigned char*,glGetString,(GLenum)) F(GLint,glGetUniformLocation,(GLuint,const char*))
F(void,glLinkProgram,(GLuint)) F(void,glPixelStorei,(GLenum,GLint)) F(void,glReadPixels,(GLint,GLint,GLsizei,GLsizei,GLenum,GLenum,void*)) F(void,glShaderSource,(GLuint,GLsizei,const char**,const GLint*)) F(void,glTexImage2D,(GLenum,GLint,GLint,GLsizei,GLsizei,GLint,GLenum,GLenum,const void*))
F(void,glTexParameteri,(GLenum,GLenum,GLint)) F(void,glTexSubImage2D,(GLenum,GLint,GLint,GLint,GLsizei,GLsizei,GLenum,GLenum,const void*)) F(void,glUniform1f,(GLint,GLfloat)) F(void,glUniform1i,(GLint,GLint)) F(void,glUniform2f,(GLint,GLfloat,GLfloat)) F(void,glUniform3f,(GLint,GLfloat,GLfloat,GLfloat))
F(void,glUniform4f,(GLint,GLfloat,GLfloat,GLfloat,GLfloat)) F(void,glUniform4fv,(GLint,GLsizei,const GLfloat*)) F(void,glUseProgram,(GLuint)) F(void,glVertexAttribPointer,(GLuint,GLint,GLenum,GLboolean,GLsizei,const void*)) F(void,glViewport,(GLint,GLint,GLsizei,GLsizei))

static EGLDisplay D; static EGLContext C; static EGLSurface S; static EGLConfig cfg;
JNIEXPORT jstring JNICALL Java_fr_maman_vocal_Ecran_ouvrir(JNIEnv* e, jclass c, jstring egl, jstring gles, jboolean angle, jint l, jint h){
  if(!E){
    const char* a=(*e)->GetStringUTFChars(e,egl,0); const char* b=(*e)->GetStringUTFChars(e,gles,0);
    G = dlopen(b,RTLD_NOW|RTLD_GLOBAL); if(!G){ fprintf(stderr,"%s\n",dlerror()); return 0; } E = dlopen(a,RTLD_NOW|RTLD_GLOBAL); if(!E){ fprintf(stderr,"%s\n",dlerror()); return 0; }
    L(glActiveTexture);L(glAttachShader);L(glBindAttribLocation);L(glBindBuffer);L(glBindFramebuffer);L(glBindTexture);L(glBlendFuncSeparate);L(glBufferData);L(glCheckFramebufferStatus);L(glClear);L(glCompileShader);L(glCreateProgram);L(glCreateShader);L(glDeleteProgram);L(glDeleteShader);L(glDeleteTextures);L(glDisable);L(glDisableVertexAttribArray);L(glDrawArrays);L(glEnable);L(glEnableVertexAttribArray);L(glFinish);L(glFramebufferTexture2D);L(glGenBuffers);L(glGenFramebuffers);L(glGenTextures);L(glGenerateMipmap);L(glGetError);L(glGetProgramInfoLog);L(glGetProgramiv);L(glGetShaderInfoLog);L(glGetShaderiv);L(glGetString);L(glGetUniformLocation);L(glLinkProgram);L(glPixelStorei);L(glReadPixels);L(glShaderSource);L(glTexImage2D);L(glTexParameteri);L(glTexSubImage2D);L(glUniform1f);L(glUniform1i);L(glUniform2f);L(glUniform3f);L(glUniform4f);L(glUniform4fv);L(glUseProgram);L(glVertexAttribPointer);L(glViewport);
    void*(*gp)(const char*) = dlsym(E,"eglGetProcAddress"); EGLDisplay(*gpd)(EGLint,void*,const EGLint*) = gp("eglGetPlatformDisplayEXT");
    if(angle){ EGLint at[]={0x3203,0x3450,0x3209,0x3487,0x3038}; D = gpd(0x3202,0,at); }                              // ANGLE, Vulkan, SwiftShader
    else D = gpd(0x31DD,0,0);                                                                                         // Mesa sans écran
    EGLint ma=0,mi=0; unsigned(*ini)(EGLDisplay,EGLint*,EGLint*)=dlsym(E,"eglInitialize"); if(!ini(D,&ma,&mi)){ fprintf(stderr,"eglInitialize\n"); return 0; }
    unsigned(*bind)(EGLint)=dlsym(E,"eglBindAPI"); bind(0x30A0);
    EGLint ca[]={0x3040,4,0x3033,1,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038},n=0; unsigned(*ch)(EGLDisplay,const EGLint*,EGLConfig*,EGLint,EGLint*)=dlsym(E,"eglChooseConfig"); if(!ch(D,ca,&cfg,1,&n)||n<1){ fprintf(stderr,"eglChooseConfig\n"); return 0; }
    EGLint xa[]={0x3098,2,0x3038}; EGLContext(*cc)(EGLDisplay,EGLConfig,EGLContext,const EGLint*)=dlsym(E,"eglCreateContext"); C = cc(D,cfg,0,xa); if(!C){ fprintf(stderr,"contexte\n"); return 0; }
  }
  EGLint pa[]={0x3057,l,0x3056,h,0x3038}; EGLSurface(*ps)(EGLDisplay,EGLConfig,const EGLint*)=dlsym(E,"eglCreatePbufferSurface"); S = ps(D,cfg,pa);
  unsigned(*mc)(EGLDisplay,EGLSurface,EGLSurface,EGLContext)=dlsym(E,"eglMakeCurrent"); if(!mc(D,S,S,C)){ fprintf(stderr,"eglMakeCurrent\n"); return 0; }
  return (*e)->NewStringUTF(e,(const char*)p_glGetString(0x1F01));
}
#define J(r,n) JNIEXPORT r JNICALL Java_android_opengl_GLES20_##n
#define JC JNIEnv* e, jclass c
static void* adr(JNIEnv* e, jobject b){ return b ? (*e)->GetDirectBufferAddress(e,b) : 0; }
J(void,glActiveTexture)(JC,jint a){p_glActiveTexture(a);} J(void,glAttachShader)(JC,jint a,jint b){p_glAttachShader(a,b);}
J(void,glBindAttribLocation)(JC,jint a,jint b,jstring s){const char*x=(*e)->GetStringUTFChars(e,s,0);p_glBindAttribLocation(a,b,x);(*e)->ReleaseStringUTFChars(e,s,x);}
J(void,glBindBuffer)(JC,jint a,jint b){p_glBindBuffer(a,b);} J(void,glBindFramebuffer)(JC,jint a,jint b){p_glBindFramebuffer(a,b);} J(void,glBindTexture)(JC,jint a,jint b){p_glBindTexture(a,b);}
J(void,glBlendFuncSeparate)(JC,jint a,jint b,jint d,jint f){p_glBlendFuncSeparate(a,b,d,f);} J(void,glBufferData)(JC,jint a,jint n,jobject b,jint u){p_glBufferData(a,n,adr(e,b),u);} J(jint,glCheckFramebufferStatus)(JC,jint a){return p_glCheckFramebufferStatus(a);}
J(void,glClear)(JC,jint a){p_glClear(a);} J(void,glCompileShader)(JC,jint a){p_glCompileShader(a);} J(jint,glCreateProgram)(JC){return p_glCreateProgram();} J(jint,glCreateShader)(JC,jint a){return p_glCreateShader(a);}
J(void,glDeleteProgram)(JC,jint a){p_glDeleteProgram(a);} J(void,glDeleteShader)(JC,jint a){p_glDeleteShader(a);}
#define ARR(nom,fn) J(void,nom)(JC,jint n,jintArray t,jint o){jint*x=(*e)->GetIntArrayElements(e,t,0);fn(n,(GLuint*)x+o);(*e)->ReleaseIntArrayElements(e,t,x,0);}
ARR(glDeleteTextures,p_glDeleteTextures) ARR(glGenBuffers,p_glGenBuffers) ARR(glGenFramebuffers,p_glGenFramebuffers) ARR(glGenTextures,p_glGenTextures)
J(void,glDisable)(JC,jint a){p_glDisable(a);} J(void,glDisableVertexAttribArray)(JC,jint a){p_glDisableVertexAttribArray(a);} J(void,glDrawArrays)(JC,jint a,jint b,jint n){p_glDrawArrays(a,b,n);} J(void,glEnable)(JC,jint a){p_glEnable(a);} J(void,glEnableVertexAttribArray)(JC,jint a){p_glEnableVertexAttribArray(a);}
J(void,glFinish)(JC){p_glFinish();} J(void,glFramebufferTexture2D)(JC,jint a,jint b,jint d,jint t,jint l){p_glFramebufferTexture2D(a,b,d,t,l);} J(void,glGenerateMipmap)(JC,jint a){p_glGenerateMipmap(a);} J(jint,glGetError)(JC){return p_glGetError();}
J(jstring,glGetProgramInfoLog)(JC,jint a){char b[4000]={0};p_glGetProgramInfoLog(a,3999,0,b);return (*e)->NewStringUTF(e,b);} J(jstring,glGetShaderInfoLog)(JC,jint a){char b[4000]={0};p_glGetShaderInfoLog(a,3999,0,b);return (*e)->NewStringUTF(e,b);}
J(void,glGetProgramiv)(JC,jint a,jint q,jintArray t,jint o){jint x=0;p_glGetProgramiv(a,q,&x);(*e)->SetIntArrayRegion(e,t,o,1,&x);} J(void,glGetShaderiv)(JC,jint a,jint q,jintArray t,jint o){jint x=0;p_glGetShaderiv(a,q,&x);(*e)->SetIntArrayRegion(e,t,o,1,&x);}
J(jstring,glGetString0)(JC,jint a){return (*e)->NewStringUTF(e,(const char*)p_glGetString(a));} J(jint,glGetUniformLocation)(JC,jint a,jstring s){const char*x=(*e)->GetStringUTFChars(e,s,0);jint r=p_glGetUniformLocation(a,x);(*e)->ReleaseStringUTFChars(e,s,x);return r;}
J(void,glLinkProgram)(JC,jint a){p_glLinkProgram(a);} J(void,glPixelStorei)(JC,jint a,jint b){p_glPixelStorei(a,b);} J(void,glReadPixels)(JC,jint x,jint y,jint l,jint h,jint f,jint t,jobject b){p_glReadPixels(x,y,l,h,f,t,adr(e,b));}
J(void,glShaderSource)(JC,jint a,jstring s){const char*x=(*e)->GetStringUTFChars(e,s,0);p_glShaderSource(a,1,&x,0);(*e)->ReleaseStringUTFChars(e,s,x);}
J(void,glTexImage2D)(JC,jint a,jint n,jint i,jint l,jint h,jint b,jint f,jint t,jobject p){p_glTexImage2D(a,n,i,l,h,b,f,t,adr(e,p));} J(void,glTexSubImage2D)(JC,jint a,jint n,jint x,jint y,jint l,jint h,jint f,jint t,jobject p){p_glTexSubImage2D(a,n,x,y,l,h,f,t,adr(e,p));} J(void,glTexParameteri)(JC,jint a,jint b,jint v){p_glTexParameteri(a,b,v);}
J(void,glUniform1f)(JC,jint u,jfloat a){p_glUniform1f(u,a);} J(void,glUniform1i)(JC,jint u,jint a){p_glUniform1i(u,a);} J(void,glUniform2f)(JC,jint u,jfloat a,jfloat b){p_glUniform2f(u,a,b);} J(void,glUniform3f)(JC,jint u,jfloat a,jfloat b,jfloat d){p_glUniform3f(u,a,b,d);} J(void,glUniform4f)(JC,jint u,jfloat a,jfloat b,jfloat d,jfloat f){p_glUniform4f(u,a,b,d,f);}
J(void,glUniform4fv)(JC,jint u,jint n,jfloatArray t,jint o){jfloat*x=(*e)->GetFloatArrayElements(e,t,0);p_glUniform4fv(u,n,x+o);(*e)->ReleaseFloatArrayElements(e,t,x,2);}
J(void,glUseProgram)(JC,jint a){p_glUseProgram(a);} J(void,glVertexAttribPointer)(JC,jint i,jint n,jint t,jboolean z,jint s,jint o){p_glVertexAttribPointer(i,n,t,z,s,(void*)(intptr_t)o);} J(void,glViewport)(JC,jint x,jint y,jint l,jint h){p_glViewport(x,y,l,h);}
// ------------------------------------------------------------------ EGL14, pour le vrai moteur
static void* s(const char* n){ return dlsym(E,n); }
#define JE(r,n) JNIEXPORT r JNICALL Java_android_opengl_EGL14_##n
JE(jlong,contexte)(JC){ EGLint xa[]={0x3098,2,0x3038}; EGLContext(*cc)(EGLDisplay,EGLConfig,EGLContext,const EGLint*)=s("eglCreateContext"); return (jlong)(intptr_t)cc(D,cfg,0,xa); }
JE(jlong,surface)(JC,jint l,jint h){ EGLint pa[]={0x3057,l,0x3056,h,0x3038}; EGLSurface(*ps)(EGLDisplay,EGLConfig,const EGLint*)=s("eglCreatePbufferSurface"); return (jlong)(intptr_t)ps(D,cfg,pa); }
JE(jboolean,courant)(JC,jlong su,jlong co){ unsigned(*mc)(EGLDisplay,EGLSurface,EGLSurface,EGLContext)=s("eglMakeCurrent"); return mc(D,(void*)(intptr_t)su,(void*)(intptr_t)su,(void*)(intptr_t)co)!=0; }
JE(void,detruireSurface)(JC,jlong su){ unsigned(*f)(EGLDisplay,EGLSurface)=s("eglDestroySurface"); f(D,(void*)(intptr_t)su); }
JE(void,detruireContexte)(JC,jlong co){ unsigned(*f)(EGLDisplay,EGLContext)=s("eglDestroyContext"); f(D,(void*)(intptr_t)co); }
JE(void,lacher)(JC){ unsigned(*f)(void)=s("eglReleaseThread"); f(); }
