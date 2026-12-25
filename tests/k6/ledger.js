import http from 'k6/http';
import { check, sleep } from 'k6';
import crypto from 'k6/crypto';
import { Trend, Counter } from 'k6/metrics';

const fixtures = JSON.parse(open(__ENV.LOAD_FIXTURES));
const base = __ENV.TEST_BASE_URL;
const latency = new Trend('operation_duration', true);
const outcomes = new Counter('operation_outcomes');
let csrf;
export const options = {
  noCookiesReset: true,
  scenarios: {
    reads: {executor:'constant-vus', vus:2, duration:'5s', exec:'reads'},
    writes: {executor:'constant-vus', vus:2, duration:'10s', startTime:'5s', exec:'writes'},
    duplicates: {executor:'constant-vus', vus:2, duration:'10s', startTime:'15s', exec:'duplicates'},
    contention: {executor:'constant-vus', vus:4, duration:'10s', startTime:'25s', exec:'contention'},
  },
  thresholds: {
    checks:['rate==1'],
    'operation_duration{workload:read}':['p(95)>=0'],
    'operation_duration{workload:write}':['p(95)>=0'],
    'operation_duration{workload:duplicate}':['p(95)>=0'],
    'operation_duration{workload:contention}':['p(95)>=0'],
    'operation_outcomes{status:200}':['count>=0'],
    'operation_outcomes{status:201}':['count>=0'],
    'operation_outcomes{status:409}':['count>=0'],
  },
  summaryTrendStats: ['avg','min','med','max','p(50)','p(95)','p(99)'],
};
function key() {
  const bytes = new Uint8Array(crypto.randomBytes(16));
  bytes[6] = (bytes[6] & 15) | 64; bytes[8] = (bytes[8] & 63) | 128;
  const hex = Array.from(bytes, b => b.toString(16).padStart(2,'0')).join('');
  return `${hex.slice(0,8)}-${hex.slice(8,12)}-${hex.slice(12,16)}-${hex.slice(16,20)}-${hex.slice(20)}`;
}
function login() {
  if (csrf) return;
  const session = http.get(`${base}/api/v1/session`, {tags:{phase:'authentication'}}).json();
  const result = http.post(`${base}/api/v1/session`, {username:'mina', password:__ENV.DEMO_PASSWORD}, {headers:{'X-CSRF-TOKEN':session.csrfToken}, tags:{phase:'authentication'}});
  check(result, {'login successful':r => r.status === 204});
  csrf = http.get(`${base}/api/v1/session`, {tags:{phase:'authentication'}}).json().csrfToken;
}
function post(pair, amount, requestKey, workload) {
  login();
  const response = http.post(`${base}/api/v1/transfers`, JSON.stringify({fromAccountId:pair[0],toAccountId:pair[1],amount,currency:'EUR'}),
    {headers:{'Content-Type':'application/json','X-CSRF-TOKEN':csrf,'Idempotency-Key':requestKey},tags:{workload},responseCallback:http.expectedStatuses(201,409)});
  latency.add(response.timings.duration, {workload}); outcomes.add(1,{workload,status:String(response.status)});
  return response;
}
export function reads() {
  login(); const response = http.get(`${base}/api/v1/accounts`, {tags:{workload:'read'}});
  latency.add(response.timings.duration,{workload:'read'}); outcomes.add(1,{workload:'read',status:String(response.status)});
  check(response, {'read successful':r=>r.status===200}); sleep(0.15);
}
export function writes() {
  const pair = fixtures.pairs[(__VU-1)%fixtures.pairs.length];
  check(post(__ITER%2 ? [...pair].reverse() : pair,'0.01',key(),'write'), {'write posted':r=>r.status===201}); sleep(0.15);
}
export function duplicates() {
  const pair = fixtures.pairs[(__VU-1)%fixtures.pairs.length]; const requestKey=key();
  const first=post(pair,'0.01',requestKey,'duplicate'); const second=post(pair,'0.01',requestKey,'duplicate');
  check(first, {'first posted':r=>r.status===201}); check(second, {'same receipt':r=>r.status===201 && r.json().id===first.json().id}); sleep(0.15);
}
export function contention() {
  check(post(fixtures.contention,'80.00',key(),'contention'), {'expected contention outcome':r=>r.status===201 || (r.status===409 && r.json().code==='INSUFFICIENT_FUNDS')}); sleep(0.15);
}
