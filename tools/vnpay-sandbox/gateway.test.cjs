'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const { createGateway, UPSTREAM_IPN_PATH } = require('./gateway.cjs');
async function fixture(t, responder) {
  const calls = [];
  const backend = http.createServer((req, res) => {
    calls.push({ path: req.url, headers: req.headers, method: req.method });
    if (responder) return responder(req, res);
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({ RspCode: '97', Message: 'Internal patient information', secret: 'must-not-leak' }));
  });
  await new Promise(resolve => backend.listen(0, '127.0.0.1', resolve));
  const gateway = createGateway({ upstreamPort: backend.address().port, timeout: 1000 });
  await new Promise(resolve => gateway.listen(0, '127.0.0.1', resolve));
  t.after(async () => { await Promise.all([new Promise(r => gateway.close(r)), new Promise(r => backend.close(r))]); });
  const request = (path, { method = 'GET', headers = {} } = {}) => new Promise((resolve, reject) => {
    const req = http.request({ hostname: '127.0.0.1', port: gateway.address().port, path, method, headers }, res => {
      const chunks = []; res.on('data', c => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks).toString('utf8') }));
    });
    req.on('error', reject); req.end();
  });
  return { calls, request };
}
test('website is static and does not query Spring Boot', async t => {
  const f = await fixture(t); const r = await f.request('/');
  assert.equal(r.status, 200); assert.match(r.body, /VNPay Sandbox/); assert.equal(f.calls.length, 0);
  assert.doesNotMatch(r.body, /HTTTBENHVIEN_SPRING_TEST|Admin\/Account/);
});
test('root HEAD is supported without a body', async t => {
  const f = await fixture(t); const r = await f.request('/', { method: 'HEAD' });
  assert.equal(r.status, 200); assert.equal(r.body, ''); assert.equal(f.calls.length, 0);
});
for (const path of ['/Admin', '/Admin/Account/Login', '/Admin/CashierWorkspace/PaymentNotificationVnpay', '/test-db', '/actuator/env', '/assets/a', '/vnpay/ipn/', '/vnpay%2fipn', '/%41dmin', '//vnpay/ipn', '/vnpay/ipn;anything', 'http://localhost:8081/vnpay/ipn']) {
  test(`blocks non-allowlisted path ${path}`, async t => {
    const f = await fixture(t); const r = await f.request(path);
    assert.equal(r.status, 404); assert.equal(f.calls.length, 0); assert.equal(r.headers.location, undefined);
  });
}
test('forwards only the IPN path and preserves encoded query and duplicate values', async t => {
  const f = await fixture(t);
  const query = '?vnp_OrderInfo=Test%20a%2Bb&vnp_TxnRef=TEST&vnp_TxnRef=SECOND';
  const r = await f.request('/vnpay/ipn' + query);
  assert.equal(r.status, 200); assert.equal(f.calls[0].path, UPSTREAM_IPN_PATH + query);
  assert.equal(f.calls[0].method, 'GET');
});
test('does not forward cookies or authorization and sanitizes the response', async t => {
  const f = await fixture(t);
  const r = await f.request('/vnpay/ipn', { headers: { Cookie: 'session=private', Authorization: 'Bearer private' } });
  assert.equal(f.calls[0].headers.cookie, undefined); assert.equal(f.calls[0].headers.authorization, undefined);
  assert.deepEqual(JSON.parse(r.body), { RspCode: '97', Message: 'Invalid checksum or sandbox credentials not configured' });
  assert.equal(r.headers['set-cookie'], undefined); assert.equal(r.headers['cache-control'], 'no-store');
});
for (const method of ['POST', 'PUT', 'DELETE', 'OPTIONS', 'HEAD']) {
  test(`blocks ${method} on IPN`, async t => {
    const f = await fixture(t); const r = await f.request('/vnpay/ipn', { method });
    assert.equal(r.status, 405); assert.equal(f.calls.length, 0);
  });
}
test('rejects attempts to choose a proxy destination', async t => {
  const f = await fixture(t); const r = await f.request('/vnpay/ipn?url=http://localhost:8081/Admin');
  assert.equal(r.status, 400); assert.equal(f.calls.length, 0);
});
test('does not follow or expose upstream redirects and cookies', async t => {
  const f = await fixture(t, (req, res) => { res.writeHead(302, { Location: '/Admin/Account/Login', 'Set-Cookie': 'private=value' }); res.end(); });
  const r = await f.request('/vnpay/ipn');
  assert.equal(r.status, 502); assert.equal(r.headers.location, undefined); assert.equal(r.headers['set-cookie'], undefined);
});
test('does not expose upstream errors or stack traces', async t => {
  const f = await fixture(t, (req, res) => { res.writeHead(500); res.end('sensitive stack trace'); });
  const r = await f.request('/vnpay/ipn');
  assert.equal(r.status, 502); assert.doesNotMatch(r.body, /sensitive|stack/);
});