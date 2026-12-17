// Node'a --require ile yüklenir (Dockerfile). Next.js, istemcinin gönderdiği X-Forwarded-For başlığını olduğu
// gibi bırakır; bu da giriş denemesi sınırını sahte bir IP ile atlatmaya izin verir. Next.js sunucusunun önünde
// başka bir vekil sunucu olmadığı için başlık her istekte bağlantının gerçek adresiyle değiştirilir.
// Önüne güvenilen bir vekil konursa TRUST_FORWARDED_FOR=true verilir ve başlık olduğu gibi kalır.
"use strict";

if (process.env.TRUST_FORWARDED_FOR !== "true") {
  // eslint-disable-next-line @typescript-eslint/no-require-imports -- node --require ile yüklenen CommonJS dosyası
  const http = require("node:http");
  const emit = http.Server.prototype.emit;
  http.Server.prototype.emit = function (event, request, ...rest) {
    if (event === "request" && request && request.headers && request.socket) {
      request.headers["x-forwarded-for"] = request.socket.remoteAddress ?? "";
    }
    return emit.call(this, event, request, ...rest);
  };
}
