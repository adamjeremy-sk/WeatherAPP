// Shifts the wall clock of a process by CLOCK_SHIFT seconds; the monotonic clock stays. For running the tests at other hours.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdlib.h>
#include <sys/time.h>
#include <time.h>
static long shift(void){ static long s; static int read_=0; if(!read_){ const char*e=getenv("CLOCK_SHIFT"); s=e?atol(e):0; read_=1;} return s; }
int clock_gettime(clockid_t c, struct timespec*t){ static int(*r)(clockid_t,struct timespec*); if(!r) r=dlsym(RTLD_NEXT,"clock_gettime"); int x=r(c,t); if(x==0&&(c==CLOCK_REALTIME||c==CLOCK_REALTIME_COARSE)) t->tv_sec+=shift(); return x; }
int gettimeofday(struct timeval*t, void*z){ static int(*r)(struct timeval*,void*); if(!r) r=dlsym(RTLD_NEXT,"gettimeofday"); int x=r(t,z); if(x==0) t->tv_sec+=shift(); return x; }
time_t time(time_t*p){ struct timespec t; clock_gettime(CLOCK_REALTIME,&t); if(p)*p=t.tv_sec; return t.tv_sec; }
