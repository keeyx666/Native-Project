import net from 'node:net';
import http from 'node:http';

const smtpHost = '127.0.0.1';
const smtpPort = Number(process.env.CAPACITY_SMTP_PORT || 2525);
const httpPort = Number(process.env.CAPACITY_SMTP_HTTP_PORT || 2526);
const inbox = new Map();

function reply(socket, line) {
  if (!socket.destroyed) socket.write(line + '\r\n');
}

const smtp = net.createServer((socket) => {
  socket.setEncoding('utf8');
  socket.setNoDelay(true);
  let input = '';
  let mode = 'command';
  let message = '';
  let recipient = '';
  let authMode = '';

  reply(socket, '220 keeyx-capacity.local ESMTP ready');

  function processInput() {
    while (input.length) {
      if (mode === 'data') {
        const end = input.indexOf('\r\n.\r\n');
        if (end < 0) {
          if (input.length > 4) {
            message += input.slice(0, -4);
            input = input.slice(-4);
          }
          return;
        }
        message += input.slice(0, end);
        message = message.replace(/^\.\./gm, '.');
        input = input.slice(end + 5);
        mode = 'command';
        const match = message.match(/(?:^|\r?\n)(\d{6})(?=\r?\n)/);
        if (recipient && match) inbox.set(recipient.toLowerCase(), { code: match[1], receivedAt: new Date().toISOString() });
        reply(socket, '250 2.0.0 accepted by isolated test sink');
        message = '';
        recipient = '';
        continue;
      }

      const end = input.indexOf('\r\n');
      if (end < 0) return;
      const line = input.slice(0, end);
      input = input.slice(end + 2);
      const upper = line.toUpperCase();

      if (authMode === 'plain') {
        authMode = '';
        reply(socket, '235 2.7.0 authentication accepted');
      } else if (authMode === 'login-user') {
        authMode = 'login-pass';
        reply(socket, '334 UGFzc3dvcmQ6');
      } else if (authMode === 'login-pass') {
        authMode = '';
        reply(socket, '235 2.7.0 authentication accepted');
      } else if (upper.startsWith('EHLO ')) {
        socket.write('250-keeyx-capacity.local\r\n250-AUTH PLAIN LOGIN\r\n250 SIZE 10485760\r\n');
      } else if (upper.startsWith('HELO ')) {
        reply(socket, '250 keeyx-capacity.local');
      } else if (upper.startsWith('AUTH PLAIN ')) {
        reply(socket, '235 2.7.0 authentication accepted');
      } else if (upper === 'AUTH PLAIN') {
        authMode = 'plain';
        reply(socket, '334 ');
      } else if (upper === 'AUTH LOGIN') {
        authMode = 'login-user';
        reply(socket, '334 VXNlcm5hbWU6');
      } else if (upper.startsWith('MAIL FROM:')) {
        reply(socket, '250 2.1.0 sender accepted');
      } else if (upper.startsWith('RCPT TO:')) {
        recipient = line.slice(line.indexOf(':') + 1).trim().replace(/^<|>$/g, '');
        reply(socket, '250 2.1.5 recipient accepted');
      } else if (upper === 'DATA') {
        mode = 'data';
        reply(socket, '354 end with <CRLF>.<CRLF>');
      } else if (upper === 'RSET' || upper === 'NOOP') {
        reply(socket, '250 2.0.0 ok');
      } else if (upper === 'QUIT') {
        reply(socket, '221 2.0.0 closing connection');
        socket.end();
      } else {
        reply(socket, '250 2.0.0 ok');
      }
    }
  }

  socket.on('data', (chunk) => {
    input += chunk;
    processInput();
  });
  socket.on('error', () => {});
});

const httpServer = http.createServer((req, res) => {
  if (req.method === 'GET' && req.url === '/healthz') {
    res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify({ status: 'ok', storedMessages: inbox.size }));
    return;
  }

  const url = new URL(req.url || '/', 'http://127.0.0.1');
  if (req.method === 'GET' && url.pathname === '/code') {
    const email = String(url.searchParams.get('email') || '').trim().toLowerCase();
    const entry = inbox.get(email);
    res.writeHead(entry ? 200 : 404, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
    res.end(JSON.stringify(entry || { error: 'message_not_received' }));
    return;
  }

  res.writeHead(404, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify({ error: 'not_found' }));
});

smtp.listen(smtpPort, smtpHost, () => console.log(`Isolated SMTP sink listening on ${smtpHost}:${smtpPort}`));
httpServer.listen(httpPort, smtpHost, () => console.log(`Isolated SMTP inspector listening on ${smtpHost}:${httpPort}`));

function shutdown() {
  smtp.close();
  httpServer.close();
}
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
