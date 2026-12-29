#include <jni.h>
#include <unistd.h>
#include <cstdint>
extern "C" int guarly_touch_run(const char*,const char*,int,int,uint64_t,uint64_t,uint64_t,float,float,int,int,float,float,float,float,bool,int,int);
extern "C" JNIEXPORT jint JNICALL
Java_com_example_ui_zayon_touch_ManualTouchUserService_nativeRun(
        JNIEnv* env,jclass,jstring device,jstring expectedName,jint vendor,jint product,
        jlong dev,jlong inode,jlong rdev,jfloat x,jfloat y,jint rotation,jint zone,jfloat focusX,jfloat focusY,jfloat radiusX,jfloat radiusY,jboolean acceleration,jint controlFd,jint statusFd) {
    const char* path=device?env->GetStringUTFChars(device,nullptr):nullptr;
    const char* name=path&&expectedName?env->GetStringUTFChars(expectedName,nullptr):nullptr;
    if(!path||!name){
        if(path)env->ReleaseStringUTFChars(device,path);
        if(controlFd>=0)close(controlFd);
        if(statusFd>=0&&statusFd!=controlFd)close(statusFd);
        return 2;
    }
    int result=guarly_touch_run(path,name,vendor,product,static_cast<uint64_t>(dev),static_cast<uint64_t>(inode),
        static_cast<uint64_t>(rdev),x,y,rotation,zone,focusX,focusY,radiusX,radiusY,acceleration==JNI_TRUE,controlFd,statusFd);
    env->ReleaseStringUTFChars(expectedName,name);
    env->ReleaseStringUTFChars(device,path);
    return result;
}
