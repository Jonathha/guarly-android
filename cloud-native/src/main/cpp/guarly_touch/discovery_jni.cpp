#include <jni.h>
#include <cstdint>
#include <cstring>
#include <vector>
extern "C" int guarly_touch_identity_diagnostic(const char*, char*, size_t,int*,int*,int*,uint64_t*,uint64_t*,uint64_t*,int*,int*);
extern "C" void guarly_touch_uinput_diagnostic(int[6]);
namespace {
void put(std::vector<jbyte>& out,uint64_t value,int width){
  for(int i=0;i<width;++i)out.push_back(static_cast<jbyte>((value>>(8*i))&255));
}
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_ui_zayon_touch_ManualTouchDiscovery_nativeProbe(JNIEnv* env,jclass,jstring device){
  if(!device)return nullptr;
  const char* path=env->GetStringUTFChars(device,nullptr);
  if(!path)return nullptr;
  char name[256]{};int compatible=0,vendor=0,product=0;uint64_t dev=0,inode=0,rdev=0;
  int stage=0,error=0;
  int n=guarly_touch_identity_diagnostic(path,name,sizeof(name),&compatible,&vendor,&product,&dev,&inode,&rdev,&stage,&error);
  env->ReleaseStringUTFChars(device,path);
  std::vector<jbyte> encoded;
  if(n<1){
    // Existing callers already reject packets <=36 bytes. Success wire is unchanged.
    put(encoded,0x31465447U,4);put(encoded,stage,4);put(encoded,error,4);
  }else{
    put(encoded,compatible,4);put(encoded,vendor,4);put(encoded,product,4);
    put(encoded,dev,8);put(encoded,inode,8);put(encoded,rdev,8);
    encoded.insert(encoded.end(),reinterpret_cast<jbyte*>(name),reinterpret_cast<jbyte*>(name)+n);
  }
  jbyteArray result=env->NewByteArray(static_cast<jsize>(encoded.size()));
  if(result)env->SetByteArrayRegion(result,0,static_cast<jsize>(encoded.size()),encoded.data());
  return result;
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_example_ui_zayon_touch_ManualTouchDiscovery_nativeUinputProbe(JNIEnv* env,jclass){
  int data[6]{};
  guarly_touch_uinput_diagnostic(data);
  jint encoded[6]{};
  for(int i=0;i<6;i++)encoded[i]=data[i];
  jintArray result=env->NewIntArray(6);
  if(result)env->SetIntArrayRegion(result,0,6,encoded);
  return result;
}

extern "C" bool guarly_touch_no_abs_identity(const char*,uint64_t[3]);
extern "C" JNIEXPORT jlongArray JNICALL
Java_com_example_ui_zayon_touch_ManualTouchDiscovery_nativeNoAbsProof(JNIEnv* env,jclass,jstring device){
  if(!device)return nullptr;
  const char* path=env->GetStringUTFChars(device,nullptr);
  if(!path)return nullptr;
  uint64_t stat[3]{};
  bool ok=guarly_touch_no_abs_identity(path,stat);
  env->ReleaseStringUTFChars(device,path);
  if(!ok)return nullptr;
  jlong fields[3]{};
  for(int i=0;i<3;i++)fields[i]=static_cast<jlong>(stat[i]);
  jlongArray result=env->NewLongArray(3);
  if(result)env->SetLongArrayRegion(result,0,3,fields);
  return result;
}
