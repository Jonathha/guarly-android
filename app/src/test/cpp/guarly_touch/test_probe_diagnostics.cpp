#include <cassert>
#include <cerrno>
#include <cstdio>
#include <cstdint>
#include <sys/stat.h>
extern "C" int guarly_touch_identity_diagnostic(const char*,char*,size_t,int*,int*,int*,uint64_t*,uint64_t*,uint64_t*,int*,int*);
extern "C" int guarly_touch_identity(const char*,char*,size_t,int*,int*,int*,uint64_t*,uint64_t*,uint64_t*);
extern "C" void guarly_touch_uinput_diagnostic(int[6]);
int main(){
  char name[256]{};
  int compatible=0,vendor=0,product=0,stage=-1,error=-1;
  uint64_t dev=0,inode=0,rdev=0;
  assert(guarly_touch_identity_diagnostic("/not-an-event",name,sizeof(name),&compatible,&vendor,&product,&dev,&inode,&rdev,&stage,&error)==-1);
  assert(stage==1&&error==0);
  struct stat st{};
  // A deliberately absent event index, without opening/reading any real touch input.
  const char* missing="/dev/input/event99999";
  if(lstat(missing,&st)<0){
    assert(guarly_touch_identity_diagnostic(missing,name,sizeof(name),&compatible,&vendor,&product,&dev,&inode,&rdev,&stage,&error)==-1);
    assert(stage==2&&error>0);
    assert(guarly_touch_identity(missing,name,sizeof(name),&compatible,&vendor,&product,&dev,&inode,&rdev)==-1);
  }
  // This metadata-only diagnostic opens and immediately releases the node.
  int result[6]{};
  guarly_touch_uinput_diagnostic(result);
  assert(result[0]>=1&&result[0]<=6);
  assert(result[1]>=0);
  if(result[0]==2)assert(result[3]>=1&&result[3]<=6);
  else assert(result[3]==0&&result[4]==0&&result[5]==0);
  std::printf("PASS native stages; uinput stages=%d/%d errno=%d/%d\n",result[0],result[3],result[1],result[4]);
}
