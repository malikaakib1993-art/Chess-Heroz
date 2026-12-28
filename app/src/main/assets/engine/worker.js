// Runs one player's engine. Everything that could reach outside is removed before its code starts.
(function (global) {
  'use strict';
  var send = global.postMessage.bind(global), last = 0;
  ['fetch', 'XMLHttpRequest', 'WebSocket', 'EventSource', 'WebTransport', 'RTCPeerConnection', 'BroadcastChannel', 'importScripts', 'indexedDB', 'caches', 'Worker', 'SharedWorker', 'Notification']
    .forEach(function (name) { try { Object.defineProperty(global, name, { value: undefined, writable: false, configurable: false }); } catch (e) { } });
  global.info = function (depth, score) {
    var now = Date.now();
    if (now - last < 100) return;
    last = now;
    send({ info: [Number(depth) || 0, Number(score) || 0] });
  };
  global.addEventListener('message', function (event) {
    var ask = event.data;
    if (!ask || !ask.fen) return;
    var began = Date.now();
    Promise.resolve().then(function () {
      if (typeof global.__choose !== 'function') throw new Error('The code has no function chooseMove(game)');
      return global.__choose(ask);
    }).then(function (move) {
      send({ ticket: ask.ticket, move: String(move), used: Date.now() - began });
    }, function (error) {
      send({ ticket: ask.ticket, error: String(error && error.message || error).slice(0, 200) });
    });
  });
})(self);
