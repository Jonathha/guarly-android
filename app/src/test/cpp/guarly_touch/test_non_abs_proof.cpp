#include <cassert>
#include <cstdint>
#include <cstddef>
#include <cstdio>
#include <linux/input.h>
#include <sys/stat.h>
extern "C" bool guarly_touch_proves_no_abs(const unsigned long*,size_t,int);
extern "C" bool guarly_touch_no_abs_identity(const char*,uint64_t[3]);
int main(){
 unsigned long bitmap[2]{};
 constexpr int full=EV_MAX/8+1;
 assert(!guarly_touch_proves_no_abs(nullptr,sizeof(bitmap),full));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),-1));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),0));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),full-1));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(unsigned long)-1,full));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),sizeof(bitmap)+1));
 assert(guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),full));
 bitmap[EV_KEY/(8*sizeof(unsigned long))]|=1UL<<(EV_KEY%(8*sizeof(unsigned long)));
 assert(guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),full));
 bitmap[EV_ABS/(8*sizeof(unsigned long))]|=1UL<<(EV_ABS%(8*sizeof(unsigned long)));
 assert(!guarly_touch_proves_no_abs(bitmap,sizeof(bitmap),full));
 uint64_t stat[3]{};
 assert(!guarly_touch_no_abs_identity("/dev/null",stat));
 if(struct stat st{};lstat("/dev/input/event99999",&st)<0)
   assert(!guarly_touch_no_abs_identity("/dev/input/event99999",stat));
 std::puts("PASS native no-ABS proof: full bitmap, no unknown or ABS, no absent node");
}
