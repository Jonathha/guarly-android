#include "touch_transform.hpp"
#include <linux/uinput.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <fcntl.h>
#include <poll.h>
#include <unistd.h>
#include <signal.h>
#include <pthread.h>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <atomic>
#include <array>
#include <chrono>
#include <time.h>
#include <memory>
#include <string>
#include <vector>
namespace {
// BOOTTIME includes suspend, so an expired lease never survives device sleep.
struct Clock {
 using duration=std::chrono::nanoseconds;
 using time_point=std::chrono::time_point<Clock,duration>;
 static time_point now() {
    timespec t{};
    if(clock_gettime(CLOCK_BOOTTIME,&t)!=0)throw std::runtime_error("clock");
    return time_point(std::chrono::seconds(t.tv_sec)+duration(t.tv_nsec));
 }
};
using gt::Event; using gt::Axis;
constexpr int leaseMs=1500, readyMs=10000;
std::atomic<unsigned> serial{0};
struct FD { int n=-1; explicit FD(int f=-1):n(f){} ~FD(){reset();} FD(const FD&)=delete; FD& operator=(const FD&)=delete; void reset(int f=-1){if(n>=0)close(n);n=f;} explicit operator bool()const{return n>=0;} };
struct SigpipeMask { sigset_t set{},old{}; bool ok=false,hadPending=false; SigpipeMask(){sigemptyset(&set);sigaddset(&set,SIGPIPE);sigset_t pending{};sigpending(&pending);hadPending=sigismember(&pending,SIGPIPE)==1;ok=pthread_sigmask(SIG_BLOCK,&set,&old)==0;} ~SigpipeMask(){if(!ok)return;if(!hadPending){timespec z{};while(sigtimedwait(&set,nullptr,&z)>=0){}}pthread_sigmask(SIG_SETMASK,&old,nullptr);} };
struct Session { FD physical, virtualDev; bool created=false; ~Session(){physical.reset();if(created&&virtualDev)ioctl(virtualDev.n,UI_DEV_DESTROY);virtualDev.reset();} };
template<int N> struct Bits { std::array<unsigned long,(N+8*sizeof(unsigned long))/(8*sizeof(unsigned long))> b{}; bool has(int k)const{return k>=0&&k<=N&&(b[k/(8*sizeof(unsigned long))]&(1UL<<(k%(8*sizeof(unsigned long)))));}};
struct Identity { const char* name; int vendor,product; uint64_t dev,inode,rdev; };
bool matchesIdentity(int fd,const Identity& expected){
 struct stat st{}; input_id id{}; char name[256]{};
 return expected.name && expected.name[0] && fstat(fd,&st)==0 && S_ISCHR(st.st_mode) &&
 uint64_t(st.st_dev)==expected.dev && uint64_t(st.st_ino)==expected.inode && uint64_t(st.st_rdev)==expected.rdev &&
 ioctl(fd,EVIOCGID,&id)>=0 && id.vendor==expected.vendor && id.product==expected.product &&
 ioctl(fd,EVIOCGNAME(sizeof(name)),name)>=0 && name[sizeof(name)-1]==0 && strcmp(name,expected.name)==0;
}
struct Device { int slots=0,trackingMax=-1; std::vector<int> keys; std::vector<Axis> axes; std::vector<std::pair<int,input_absinfo>> abs; };
bool pathValid(const char* s){if(!s)return false;std::string p(s),base="/dev/input/event";return p.rfind(base,0)==0&&p.size()>base.size()&&p.size()<=base.size()+5&&p.find_first_not_of("0123456789",base.size())==std::string::npos;}
bool touchKey(int k){return k==BTN_TOUCH||k==BTN_TOOL_FINGER||k==BTN_TOOL_DOUBLETAP||k==BTN_TOOL_TRIPLETAP||k==BTN_TOOL_QUADTAP||k==BTN_TOOL_QUINTTAP;}
bool supportedAbs(int x){return x==ABS_X||x==ABS_Y||x==ABS_PRESSURE||x==ABS_TOOL_WIDTH||x==ABS_DISTANCE||(x>=ABS_MT_SLOT&&x<=ABS_MT_TOOL_Y);}
bool inspect(int fd,Device&d){
 struct stat st{};if(fstat(fd,&st)||!S_ISCHR(st.st_mode))return false;
 input_id id{};char name[256]{};if(ioctl(fd,EVIOCGID,&id)<0||ioctl(fd,EVIOCGNAME(sizeof(name)),name)<0||id.bustype==BUS_VIRTUAL||std::strncmp(name,"GuarlyTouch-",12)==0)return false;
 Bits<INPUT_PROP_MAX> props;Bits<EV_MAX> ev;Bits<ABS_MAX> abs;Bits<KEY_MAX> keys;Bits<MSC_MAX> msc;
 if(ioctl(fd,EVIOCGPROP(sizeof(props.b)),props.b.data())<0||!props.has(INPUT_PROP_DIRECT)||props.has(INPUT_PROP_POINTER)||props.has(INPUT_PROP_SEMI_MT))return false;
 if(ioctl(fd,EVIOCGBIT(0,sizeof(ev.b)),ev.b.data())<0||!ev.has(EV_ABS))return false;
 for(int i=0;i<=EV_MAX;++i)if(ev.has(i)&&i!=EV_SYN&&i!=EV_ABS&&i!=EV_KEY&&i!=EV_MSC)return false;
 if(ev.has(EV_MSC)){if(ioctl(fd,EVIOCGBIT(EV_MSC,sizeof(msc.b)),msc.b.data())<0)return false;for(int i=0;i<=MSC_MAX;++i)if(msc.has(i)&&i!=MSC_TIMESTAMP)return false;}
 if(ev.has(EV_KEY)){if(ioctl(fd,EVIOCGBIT(EV_KEY,sizeof(keys.b)),keys.b.data())<0)return false;for(int i=0;i<=KEY_MAX;++i)if(keys.has(i)){if(!touchKey(i))return false;d.keys.push_back(i);}}
 if(ioctl(fd,EVIOCGBIT(EV_ABS,sizeof(abs.b)),abs.b.data())<0||!abs.has(ABS_MT_SLOT)||!abs.has(ABS_MT_TRACKING_ID)||!abs.has(ABS_MT_POSITION_X)||!abs.has(ABS_MT_POSITION_Y))return false;
 for(int i=0;i<=ABS_MAX;++i)if(abs.has(i)){
   if(!supportedAbs(i))return false;
   if(i<ABS_MT_SLOT)continue;
   input_absinfo a{};if(ioctl(fd,EVIOCGABS(i),&a)<0||a.minimum>a.maximum)return false;
   if(i==ABS_MT_SLOT){if(a.minimum!=0||a.maximum<0||a.maximum>31)return false;d.slots=a.maximum+1;}
   else if(i==ABS_MT_TRACKING_ID){if(a.minimum>0||a.maximum<0)return false;d.trackingMax=a.maximum;}
   else if(i==ABS_MT_POSITION_X||i==ABS_MT_POSITION_Y){if(a.minimum>=a.maximum)return false;}
   d.abs.push_back({i,a});if(i!=ABS_MT_SLOT&&i!=ABS_MT_TRACKING_ID)d.axes.push_back({i,a.minimum,a.maximum});
 }
 return d.slots>0&&d.trackingMax>=0;
}
// Distinguish positive evidence of absent required axes from ioctl failure.
bool provesMissingTypeB(int fd) {
 Bits<ABS_MAX> abs;
 const int bytes=ioctl(fd,EVIOCGBIT(EV_ABS,sizeof(abs.b)),abs.b.data());
 if(bytes<ABS_MAX/8+1||static_cast<size_t>(bytes)>sizeof(abs.b))return false;
 return !abs.has(ABS_MT_SLOT)||!abs.has(ABS_MT_TRACKING_ID)||
        !abs.has(ABS_MT_POSITION_X)||!abs.has(ABS_MT_POSITION_Y);
}
bool setupVirtual(Session&s,const Device&d,const std::string&name){
 int f=open("/dev/uinput",O_WRONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW);if(f<0)f=open("/dev/input/uinput",O_WRONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW);s.virtualDev.reset(f);if(!s.virtualDev)return false;
 struct stat st{};if(fstat(f,&st)||!S_ISCHR(st.st_mode))return false;
 int ver=0;if(ioctl(f,UI_GET_VERSION,&ver)<0||ver<5)return false;
 if(ioctl(f,UI_SET_EVBIT,EV_ABS)<0||ioctl(f,UI_SET_PROPBIT,INPUT_PROP_DIRECT)<0)return false;
 if(!d.keys.empty()){if(ioctl(f,UI_SET_EVBIT,EV_KEY)<0)return false;for(int k:d.keys)if(ioctl(f,UI_SET_KEYBIT,k)<0)return false;}
 for(auto&kv:d.abs){uinput_abs_setup u{};u.code=static_cast<unsigned short>(kv.first);u.absinfo=kv.second;u.absinfo.value=std::clamp(0,u.absinfo.minimum,u.absinfo.maximum);if(ioctl(f,UI_SET_ABSBIT,kv.first)<0||ioctl(f,UI_ABS_SETUP,&u)<0)return false;}
 uinput_setup u{};u.id.bustype=BUS_VIRTUAL;u.id.version=1;std::strncpy(u.name,name.c_str(),sizeof(u.name)-1);
 if(ioctl(f,UI_DEV_SETUP,&u)<0||ioctl(f,UI_DEV_CREATE)<0)return false;
 s.created=true;return true;
}
bool querySlots(int fd,int count,int axis,std::vector<int>&v){v.assign(size_t(count)+1,0);v[0]=axis;return ioctl(fd,EVIOCGMTSLOTS(v.size()*sizeof(int)),v.data())>=0;}
bool neutral(int fd,const Device&d){std::vector<int>v;if(!querySlots(fd,d.slots,ABS_MT_TRACKING_ID,v))return false;for(size_t i=1;i<v.size();++i)if(v[i]!=-1)return false;Bits<KEY_MAX> keys;if(!d.keys.empty()){if(ioctl(fd,EVIOCGKEY(sizeof(keys.b)),keys.b.data())<0)return false;for(int k:d.keys)if(keys.has(k))return false;}return true;}
bool drainIdle(int fd,bool strict,bool requireStable=false){input_event b[64];for(int r=0;r<64;++r){ssize_t n=read(fd,b,sizeof(b));if(n<0&&(errno==EAGAIN||errno==EWOULDBLOCK))return true;if(n<0&&errno==EINTR)continue;if(n<=0||n%sizeof(input_event))return false;for(size_t j=0;j<size_t(n)/sizeof(input_event);++j)if((b[j].type==EV_SYN&&b[j].code==SYN_DROPPED)||(requireStable&&(b[j].type==EV_ABS||b[j].type==EV_KEY))||(strict&&((b[j].type==EV_ABS&&b[j].code==ABS_MT_TRACKING_ID&&b[j].value>=0)||(b[j].type==EV_KEY&&b[j].value!=0))))return false;}return false;}
bool seedModel(int fd,const Device&d,gt::Transform&t){std::vector<int>v;for(auto&a:d.axes){if(!querySlots(fd,d.slots,a.code,v))return false;for(int i=0;i<d.slots;++i)if(!t.seed(i,a.code,v[size_t(i)+1]))return false;}input_absinfo slot{};return ioctl(fd,EVIOCGABS(ABS_MT_SLOT),&slot)>=0&&t.setCurrent(slot.value);}
bool setNonblock(int fd){int f=fcntl(fd,F_GETFL);return f>=0&&fcntl(fd,F_SETFL,f|O_NONBLOCK)>=0&&fcntl(fd,F_SETFD,FD_CLOEXEC)>=0;}
bool status(int fd,const std::string&s){std::string l=s+"\n";ssize_t n=write(fd,l.data(),l.size());return n==ssize_t(l.size());}
bool sendEvents(int fd,const std::vector<Event>&out){if(out.empty())return true;std::vector<input_event> data;data.reserve(out.size());for(auto&e:out){input_event i{};i.type=e.type;i.code=e.code;i.value=e.value;data.push_back(i);}size_t sent=0;const char* p=reinterpret_cast<const char*>(data.data());size_t len=data.size()*sizeof(input_event);while(sent<len){ssize_t n=write(fd,p+sent,len-sent);if(n<=0||n%sizeof(input_event))return false;sent+=size_t(n);}return true;}
bool validGain(float x){return std::isfinite(x)&&x>=1&&x<=5;}
int runOwned(const char* path,const Identity& expected,float gx,float gy,gt::Profile profile,FD&control,FD&output){
 if(!output||!setNonblock(output.n))return 2;
 if(!control||!setNonblock(control.n)||!pathValid(path)||!validGain(gx)||!validGain(gy)||profile.rotation<0||profile.rotation>3||profile.zone<0||profile.zone>3){if(output)status(output.n,"FAIL arguments");return 2;}
 const auto rawGains=gt::raw_gains(gx,gy,profile.rotation);
 Session s;Device d;s.physical.reset(open(path,O_RDONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW));
 if(!s.physical||!matchesIdentity(s.physical.n,expected)||!inspect(s.physical.n,d)){status(output.n,"FAIL unsupported-or-changed-source");return 3;}
 std::string name="GuarlyTouch-"+std::to_string(getpid())+"-"+std::to_string(++serial);
 if(!setupVirtual(s,d,name)){status(output.n,"FAIL virtual-device");return 4;}
 gt::Transform model(d.slots,d.axes,d.keys,rawGains.first,rawGains.second,d.trackingMax,profile);
 if(!status(output.n,"READY "+name))return 5;
 bool active=false, stopping=false;std::string failure;std::string line;auto deadline=Clock::now()+std::chrono::milliseconds(readyMs);size_t frameCount=0;
 while(!stopping&&failure.empty()){auto now=Clock::now();if(now>=deadline){failure=active?"lease-timeout":"arm-timeout";break;}int ms=int(std::chrono::duration_cast<std::chrono::milliseconds>(deadline-now).count());pollfd pf[2]={{control.n,POLLIN,0},{active?s.physical.n:-1,POLLIN,0}};
  int n=poll(pf,2,std::max(1,std::min(ms,100)));if(n<0){if(errno==EINTR)continue;failure="poll";break;}if(Clock::now()>=deadline){failure=active?"lease-timeout":"arm-timeout";break;}
  if(pf[0].revents&(POLLERR|POLLHUP|POLLNVAL)){stopping=true;break;}
  if(pf[0].revents&POLLIN){char b[128];ssize_t readN=read(control.n,b,sizeof(b));if(readN<=0){if(readN<0&&(errno==EINTR||errno==EAGAIN))continue;break;}
   for(ssize_t i=0;i<readN&&!stopping&&failure.empty();++i){char ch=b[i];if(ch=='\n'){
    if(line=="STOP"){stopping=true;break;}
    if(line=="KEEP"&&active){deadline=Clock::now()+std::chrono::milliseconds(leaseMs);if(!status(output.n,"ALIVE "+name)){failure="status-write";break;}}
    else if(!active&&line=="ARM "+name){
      if(!matchesIdentity(s.physical.n,expected)){failure="source-identity-changed";break;}
      if(!neutral(s.physical.n,d)||!drainIdle(s.physical.n,false)||!neutral(s.physical.n,d)){failure="source-not-neutral";break;}
      if(Clock::now()>=deadline){failure="arm-timeout";break;}
      if(ioctl(s.physical.n,EVIOCGRAB,1)<0){failure="source-grab-denied";break;}
      if(!neutral(s.physical.n,d)||!drainIdle(s.physical.n,true)||!neutral(s.physical.n,d)||!seedModel(s.physical.n,d,model)||!drainIdle(s.physical.n,true,true)||!neutral(s.physical.n,d)){failure="source-changed-during-arm";break;}
      if(Clock::now()>=deadline){failure="arm-timeout";break;}
      active=true;deadline=Clock::now()+std::chrono::milliseconds(leaseMs);if(!status(output.n,"ACTIVE "+name)){failure="status-write";break;}
    } else {failure="protocol";break;}line.clear();
   }else if(ch<' '||ch>'~'||line.size()>=120){failure="protocol";break;}else line.push_back(ch);}
  }
  if(stopping||!failure.empty()||!active)continue;
  if(pf[1].revents&(POLLERR|POLLHUP|POLLNVAL)){failure="source-lost";break;}
  if(pf[1].revents&POLLIN){input_event data[64];ssize_t got=read(s.physical.n,data,sizeof(data));if(got<0&&(errno==EINTR||errno==EAGAIN))continue;if(got<=0||got%sizeof(input_event)){failure="source-read";break;}
   for(size_t i=0;i<size_t(got)/sizeof(input_event);++i){auto&e=data[i];if(Clock::now()>=deadline){failure="lease-timeout";break;}if(++frameCount>4096){failure="incomplete-frame";break;}std::vector<Event> out;if(!model.feed({e.type,e.code,e.value,int64_t(e.input_event_sec)*1000000+e.input_event_usec},out)){failure="dropped-or-malformed-input";break;}if(e.type==EV_SYN&&e.code==SYN_REPORT)frameCount=0;if(!sendEvents(s.virtualDev.n,out)){failure="virtual-write";break;}}
  }
 }
 // Never wait on the synthetic output while holding the physical source.
 s.physical.reset();if(active)sendEvents(s.virtualDev.n,model.release());
 if(s.created){ioctl(s.virtualDev.n,UI_DEV_DESTROY);s.created=false;}s.virtualDev.reset();
 if(!failure.empty()){status(output.n,"FAIL "+failure);return 6;}
 status(output.n,"STOPPED");return 0;
}
}
extern "C" int guarly_touch_run(const char* path,const char* name,int vendor,int product,uint64_t dev,uint64_t inode,uint64_t rdev,float x,float y,int rotation,int zone,float focusX,float focusY,float radiusX,float radiusY,bool acceleration,int controlFd,int statusFd){
 FD control(controlFd),output(statusFd);SigpipeMask mask;
 if(controlFd==statusFd){output.n=-1;return 2;}
 if(!mask.ok)return 2;
 try{return runOwned(path,{name,vendor,product,dev,inode,rdev},x,y,{rotation,zone,focusX,focusY,radiusX,radiusY,acceleration},control,output);}catch(...){if(output)status(output.n,"FAIL internal");return 7;}
}

extern "C" int guarly_touch_probe(const char* path){
 try{
    if(!pathValid(path))return 2;
    FD fd(open(path,O_RDONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW));Device d;
    return fd&&inspect(fd.n,d)?0:3;
 }catch(...){return 7;}
}

// Stable diagnostic stages for JNI. No touch events are read.
extern "C" int guarly_touch_identity_diagnostic(const char* path, char* name, size_t capacity,
                                     int* compatible, int* vendor, int* product,
                                     uint64_t* dev, uint64_t* inode, uint64_t* rdev,
                                     int* failureStage,int* failureErrno) {
 auto fail=[&](int stage,int error){
   if(failureStage)*failureStage=stage;
   if(failureErrno)*failureErrno=error;
   return -1;
 };
 if(failureStage)*failureStage=0;
 if(failureErrno)*failureErrno=0;
 try {
   if(!pathValid(path)||!name||capacity<2||!compatible||!vendor||!product||!dev||!inode||!rdev)return fail(1,0);
   FD fd(open(path,O_RDONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW));
   if(!fd)return fail(2,errno);
   struct stat st{}; input_id id{};
   if(fstat(fd.n,&st))return fail(3,errno);
   if(!S_ISCHR(st.st_mode))return fail(4,0);
   if(ioctl(fd.n,EVIOCGID,&id)<0)return fail(5,errno);
   memset(name,0,capacity);
   if(ioctl(fd.n,EVIOCGNAME(capacity),name)<0)return fail(6,errno);
   if(name[capacity-1]!='\0'||name[0]=='\0')return fail(7,0);
   Device d;
   // The fixed-width capability field remains backward compatible: only
   // 1 means usable. 2 means a full bitmap proved missing type-B support;
   // 0 means unknown/unusable, not evidence of hardware incompatibility.
   *compatible=inspect(fd.n,d)?1:(provesMissingTypeB(fd.n)?2:0);
   *vendor=id.vendor; *product=id.product;
   *dev=st.st_dev; *inode=st.st_ino; *rdev=st.st_rdev;
   return int(strlen(name));
 }catch(...){return fail(8,0);}
}
extern "C" int guarly_touch_identity(const char* path, char* name, size_t capacity,
                                     int* compatible, int* vendor, int* product,
                                     uint64_t* dev, uint64_t* inode, uint64_t* rdev) {
 return guarly_touch_identity_diagnostic(path,name,capacity,compatible,vendor,product,dev,inode,rdev,nullptr,nullptr);
}

// Probe only the capability needed by setupVirtual, without creating, writing
// or injecting a device. Returns stage, errno and version for each path.
extern "C" void guarly_touch_uinput_diagnostic(int out[6]) {
 if(!out)return;
 for(int i=0;i<6;i++)out[i]=0;
 const char* paths[]={"/dev/uinput","/dev/input/uinput"};
 for(int i=0;i<2;i++){
   int* result=out+i*3;
   FD fd(open(paths[i],O_WRONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW));
   if(!fd){result[0]=2;result[1]=errno;continue;}
   struct stat st{};
   if(fstat(fd.n,&st)){result[0]=3;result[1]=errno;return;}
   if(!S_ISCHR(st.st_mode)){result[0]=4;return;}
   int version=0;
   if(ioctl(fd.n,UI_GET_VERSION,&version)<0){result[0]=5;result[1]=errno;return;}
   result[0]=version>=5?1:6;result[2]=version;
   return; // match setupVirtual: second path only if first open failed
 }
}

// A successful full event-type bitmap can establish that an inaccessible
// identity record is *not* a coordinate source. No event data is read.
extern "C" bool guarly_touch_proves_no_abs(const unsigned long* bits,size_t bufferBytes,int readBytes){
 constexpr size_t required=EV_MAX/8+1;
 if(!bits||bufferBytes<sizeof(unsigned long)||bufferBytes<required||readBytes<static_cast<int>(required)
        ||static_cast<size_t>(readBytes)>bufferBytes)return false;
 return (bits[EV_ABS/(8*sizeof(unsigned long))]&(1UL<<(EV_ABS%(8*sizeof(unsigned long)))))==0;
}
extern "C" bool guarly_touch_no_abs_identity(const char* path,uint64_t out[3]){
 if(!out)return false;
 try{
   if(!pathValid(path))return false;
   FD fd(open(path,O_RDONLY|O_NONBLOCK|O_CLOEXEC|O_NOFOLLOW));
   struct stat opened{},current{};
   if(!fd||fstat(fd.n,&opened)||!S_ISCHR(opened.st_mode))return false;
   Bits<EV_MAX> events;
   int bytes=ioctl(fd.n,EVIOCGBIT(0,sizeof(events.b)),events.b.data());
   if(!guarly_touch_proves_no_abs(events.b.data(),sizeof(events.b),bytes))return false;
   if(lstat(path,&current)||!S_ISCHR(current.st_mode)||opened.st_dev!=current.st_dev
      ||opened.st_ino!=current.st_ino||opened.st_rdev!=current.st_rdev)return false;
   out[0]=opened.st_dev;out[1]=opened.st_ino;out[2]=opened.st_rdev;
   return true;
 }catch(...){return false;}
}
