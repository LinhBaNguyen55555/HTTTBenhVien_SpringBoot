'use strict';
const http = require('node:http');
const PUBLIC_IPN_PATH = '/vnpay/ipn';
const UPSTREAM_IPN_PATH = '/Admin/CashierWorkspace/PaymentNotificationVnpay';
const page = `<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>VNPay Sandbox - VinhUniHospital</title><style>body{font-family:system-ui,sans-serif;max-width:720px;margin:12vh auto;padding:24px;color:#172554}h1{color:#047857}p{line-height:1.7}</style><main><h1>Thanh toán thử nghiệm VNPay</h1><p>Môi trường tích hợp VNPay Sandbox của dự án VinhUniHospital.</p><p>Trang này phục vụ đăng ký và kiểm thử kết nối thanh toán, không tiếp nhận hồ sơ bệnh nhân hoặc thanh toán thật.</p></main></html>`;
const messages = {
  '00': 'Confirm Success', '01': 'Order not found', '02': 'Order already confirmed',
  '04': 'Invalid amount or reconciliation required', '97': 'Invalid checksum or sandbox credentials not configured',
  '99': 'Payment not completed'
};
function createGateway({ upstreamPort = 18081, timeout = 8000 } = {}) {
  const server = http.createServer({ maxHeaderSize: 8192 }, (req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('X-Frame-Options', 'DENY');
    res.setHeader('Referrer-Policy', 'no-referrer');
    res.setHeader('Content-Security-Policy', "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; form-action 'none'; base-uri 'none'");
    function text(status, value) {
      res.writeHead(status, { 'Content-Type': 'text/plain; charset=utf-8' }); res.end(value);
    }
    function json(status, code) {
      if (res.headersSent || res.destroyed) return;
      res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ RspCode: code, Message: messages[code] || 'Unable to confirm payment' }));
    }
    const raw = req.url || '';
    if (raw.length > 8192) return text(414, 'URI too long');
    const question = raw.indexOf('?');
    const pathname = question === -1 ? raw : raw.slice(0, question);
    const query = question === -1 ? '' : raw.slice(question);
    // Exact raw-path allowlist. Never resolve a client-supplied host, target URL or decoded path.
    if (pathname !== '/' && pathname !== PUBLIC_IPN_PATH) return text(404, 'Not found');
    if (req.headers['transfer-encoding'] || Number(req.headers['content-length'] || 0) > 0) {
      req.resume(); return text(400, 'Request body not supported');
    }
    if (pathname === '/') {
      if (req.method !== 'GET' && req.method !== 'HEAD') return text(405, 'Method not allowed');
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
      return res.end(req.method === 'HEAD' ? undefined : page);
    }
    if (req.method !== 'GET') return text(405, 'Method not allowed');
    const params = new URLSearchParams(query);
    for (const key of params.keys()) {
      if (!/^vnp_[A-Za-z0-9_]+$/.test(key)) return text(400, 'Invalid parameter');
    }
    const upstream = http.request({
      hostname: '127.0.0.1', port: upstreamPort, method: 'GET',
      path: UPSTREAM_IPN_PATH + query,
      headers: { Accept: 'application/json', Connection: 'close' },
      maxHeaderSize: 8192
    }, response => {
      const chunks = []; let length = 0;
      response.on('data', chunk => {
        length += chunk.length;
        if (length > 16384) { upstream.destroy(); return json(502, '99'); }
        chunks.push(chunk);
      });
      response.on('end', () => {
        if (response.statusCode !== 200) return json(502, '99');
        try {
          const result = JSON.parse(Buffer.concat(chunks).toString('utf8'));
          if (!result || !Object.hasOwn(messages, result.RspCode)) return json(502, '99');
          // Do not expose upstream headers, cookies, exception text, names or extra JSON fields.
          json(200, result.RspCode);
        } catch { json(502, '99'); }
      });
      response.on('error', () => json(502, '99'));
    });
    upstream.setTimeout(timeout, () => upstream.destroy());
    upstream.on('error', () => json(502, '99'));
    req.on('aborted', () => upstream.destroy());
    upstream.end();
  });
  server.requestTimeout = 15000;
  server.headersTimeout = 10000;
  server.maxHeadersCount = 40;
  return server;
}
if (require.main === module) {
  createGateway().listen(18082, '127.0.0.1', () => console.log('Sandbox gateway listening on 127.0.0.1:18082; only / and /vnpay/ipn are allowed.'));
}
module.exports = { createGateway, PUBLIC_IPN_PATH, UPSTREAM_IPN_PATH };