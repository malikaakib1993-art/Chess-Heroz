// A small but complete engine. Change the numbers, or give this file to an AI and ask for a stronger one.
var VALUE = { p: 100, n: 320, b: 330, r: 500, q: 900, k: 0 };
var deadline = 0;

function evaluate(pos) {
  var score = 0;
  for (var i = 0; i < 64; i++) {
    var piece = pos.board[i];
    if (piece === ' ') continue;
    var white = piece < 'a', kind = piece.toLowerCase(), row = i >> 3, file = i & 7;
    var centre = 3.5 - Math.max(Math.abs(row - 3.5), Math.abs(file - 3.5));   // 0 at the edge, 3 in the middle
    var value = VALUE[kind] + centre * (kind === 'n' ? 14 : kind === 'k' ? -10 : 6);
    if (kind === 'p') value += (white ? 6 - row : row - 1) * 9;               // pawns want to go forward
    score += white ? value : -value;
  }
  return pos.white ? score : -score;                                          // from the side to move
}

function captureValue(pos, move) {
  var taken = pos.board[Chess.square(move.slice(2, 4))];
  if (taken === ' ') return move.length > 4 ? 800 : 0;
  return 1000 + VALUE[taken.toLowerCase()] * 10 - VALUE[pos.board[Chess.square(move.slice(0, 2))].toLowerCase()];
}

function ordered(pos, moves) {
  return moves.map(function (m) { return [captureValue(pos, m), m]; }).sort(function (a, b) { return b[0] - a[0]; });
}

function search(pos, depth, alpha, beta) {
  if (Date.now() > deadline) throw 'time';
  var moves = Chess.legalMoves(pos), check = Chess.inCheck(pos);
  if (!moves.length) return check ? -100000 - depth : 0;
  if (pos.half >= 100) return 0;
  if (depth <= 0) {                                                           // only follow captures from here
    var still = evaluate(pos);
    if (still >= beta || depth < -5) return still;
    if (still > alpha) alpha = still;
  }
  var list = ordered(pos, moves);
  for (var i = 0; i < list.length; i++) {
    if (depth <= 0 && !list[i][0]) break;
    var score = -search(Chess.play(pos, list[i][1]), depth - 1, -beta, -alpha);
    if (score >= beta) return score;
    if (score > alpha) alpha = score;
  }
  return alpha;
}

function chooseMove(game) {
  var pos = Chess.fromFen(game.fen);
  var list = ordered(pos, game.legalMoves).map(function (x) { return x[1]; });
  var best = list[0];
  deadline = Date.now() + game.moveTimeMs * 0.8;
  try {
    for (var depth = 1; depth <= 12; depth++) {
      var alpha = -1e9, found = best;
      list.sort(function (a, b) { return (b === best) - (a === best); });
      for (var i = 0; i < list.length; i++) {
        var score = -search(Chess.play(pos, list[i]), depth - 1, -1e9, -alpha);
        if (score > alpha) { alpha = score; found = list[i]; }
      }
      best = found;
      info(depth, alpha);
    }
  } catch (stop) { if (stop !== 'time') throw stop; }
  return best;
}
