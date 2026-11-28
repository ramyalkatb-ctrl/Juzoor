const http = require('http');
const port = process.env.PORT || 3000;
const server = http.createServer((req, res) => {
  res.writeHead(200, {'Content-Type': 'text/plain'});
  res.end('Juzoor Android Project - Sandbox is running. Ignore this server.');
});
server.listen(port, () => {
  console.log(`Dummy server running on port ${port}`);
});
