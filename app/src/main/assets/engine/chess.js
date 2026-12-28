// Chess rules for engines written by players. Squares are 0 (a8) to 63 (h1); moves are texts like "e2e4" or "e7e8q".
var Chess = (function () {
  'use strict';
  var KNIGHT = [[-2, -1], [-2, 1], [-1, -2], [-1, 2], [1, -2], [1, 2], [2, -1], [2, 1]];
  var DIAGONAL = [[-1, -1], [-1, 1], [1, -1], [1, 1]];
  var STRAIGHT = [[-1, 0], [1, 0], [0, -1], [0, 1]];
  var ALL = DIAGONAL.concat(STRAIGHT);

  function name(square) { return 'abcdefgh'[square & 7] + (8 - (square >> 3)); }
  function square(text) { return (8 - Number(text[1])) * 8 + 'abcdefgh'.indexOf(text[0]); }
  function side(piece) { return piece === ' ' ? 0 : piece < 'a' ? 1 : -1; }

  function fromFen(fen) {
    var part = fen.trim().split(/\s+/);
    var board = part[0].replace(/\//g, '').replace(/\d/g, function (n) { return '        '.slice(0, Number(n)); }).split('');
    if (board.length !== 64) throw new Error('Bad FEN: ' + fen);
    return {
      board: board, white: part[1] !== 'b', castling: part[2] && part[2] !== '-' ? part[2] : '',
      ep: part[3] && part[3] !== '-' ? square(part[3]) : -1, half: Number(part[4] || 0), full: Number(part[5] || 1)
    };
  }

  function toFen(pos) {
    var rows = [];
    for (var r = 0; r < 8; r++) rows.push(pos.board.slice(r * 8, r * 8 + 8).join('').replace(/ +/g, function (s) { return s.length; }));
    return [rows.join('/'), pos.white ? 'w' : 'b', pos.castling || '-', pos.ep < 0 ? '-' : name(pos.ep), pos.half, pos.full].join(' ');
  }

  /** Is a square attacked by White (byWhite = true) or by Black? */
  function attacked(board, target, byWhite) {
    var r = target >> 3, f = target & 7, own = byWhite ? 'PNBRQK' : 'pnbrqk', i, rr, ff, piece;
    var pawnRow = r + (byWhite ? 1 : -1);
    if (pawnRow >= 0 && pawnRow < 8) {
      if (f > 0 && board[pawnRow * 8 + f - 1] === own[0]) return true;
      if (f < 7 && board[pawnRow * 8 + f + 1] === own[0]) return true;
    }
    for (i = 0; i < 8; i++) {
      rr = r + KNIGHT[i][0]; ff = f + KNIGHT[i][1];
      if (rr >= 0 && rr < 8 && ff >= 0 && ff < 8 && board[rr * 8 + ff] === own[1]) return true;
    }
    for (i = 0; i < 8; i++) {
      var step = ALL[i], slider = i < 4 ? own[2] : own[3], first = true;
      rr = r + step[0]; ff = f + step[1];
      while (rr >= 0 && rr < 8 && ff >= 0 && ff < 8) {
        piece = board[rr * 8 + ff];
        if (piece !== ' ') { if (piece === slider || piece === own[4] || first && piece === own[5]) return true; break; }
        rr += step[0]; ff += step[1]; first = false;
      }
    }
    return false;
  }

  /** Is the side to move in check? */
  function inCheck(pos) {
    var king = pos.board.indexOf(pos.white ? 'K' : 'k');
    return king >= 0 && attacked(pos.board, king, !pos.white);
  }

  function candidates(pos) {
    var out = [], board = pos.board, mine = pos.white ? 1 : -1;
    for (var from = 0; from < 64; from++) {
      var piece = board[from];
      if (side(piece) !== mine) continue;
      var r = from >> 3, f = from & 7, kind = piece.toLowerCase(), i, rr, ff, to;
      if (kind === 'p') {
        var d = pos.white ? -1 : 1, last = pos.white ? 0 : 7, start = pos.white ? 6 : 1;
        var add = function (t) {
          if (t >> 3 === last) 'qrbn'.split('').forEach(function (p) { out.push([from, t, p]); }); else out.push([from, t, '']);
        };
        to = from + 8 * d;
        if (to >= 0 && to < 64 && board[to] === ' ') {
          add(to);
          if (r === start && board[to + 8 * d] === ' ') out.push([from, to + 8 * d, '']);
        }
        for (i = -1; i <= 1; i += 2) if (f + i >= 0 && f + i < 8 && r + d >= 0 && r + d < 8) {
          to = from + 8 * d + i;
          if (side(board[to]) === -mine || to === pos.ep) add(to);
        }
      } else {
        var steps = kind === 'n' ? KNIGHT : kind === 'b' ? DIAGONAL : kind === 'r' ? STRAIGHT : ALL;
        for (i = 0; i < steps.length; i++) {
          rr = r + steps[i][0]; ff = f + steps[i][1];
          while (rr >= 0 && rr < 8 && ff >= 0 && ff < 8) {
            to = rr * 8 + ff;
            if (side(board[to]) === mine) break;
            out.push([from, to, '']);
            if (board[to] !== ' ' || kind === 'n' || kind === 'k') break;
            rr += steps[i][0]; ff += steps[i][1];
          }
        }
        if (kind === 'k' && from === (pos.white ? 60 : 4)) {
          var rook = pos.white ? 'R' : 'r', enemy = !pos.white;
          if (pos.castling.indexOf(pos.white ? 'K' : 'k') >= 0 && board[from + 3] === rook && board[from + 1] === ' ' && board[from + 2] === ' ' &&
            !attacked(board, from, enemy) && !attacked(board, from + 1, enemy)) out.push([from, from + 2, '']);
          if (pos.castling.indexOf(pos.white ? 'Q' : 'q') >= 0 && board[from - 4] === rook && board[from - 1] === ' ' && board[from - 2] === ' ' && board[from - 3] === ' ' &&
            !attacked(board, from, enemy) && !attacked(board, from - 1, enemy)) out.push([from, from - 2, '']);
        }
      }
    }
    return out;
  }

  var CORNER = { 56: 'Q', 60: 'KQ', 63: 'K', 0: 'q', 4: 'kq', 7: 'k' };
  function make(pos, from, to, promotion) {
    var board = pos.board.slice(), piece = board[from], taken = board[to], pawn = piece === 'P' || piece === 'p';
    board[from] = ' ';
    board[to] = promotion ? (pos.white ? promotion.toUpperCase() : promotion.toLowerCase()) : piece;
    if (pawn && to === pos.ep) board[to + (pos.white ? 8 : -8)] = ' ';
    if ((piece === 'K' || piece === 'k') && Math.abs(to - from) === 2) {
      var right = to > from;
      board[right ? to - 1 : to + 1] = board[right ? to + 1 : to - 2];
      board[right ? to + 1 : to - 2] = ' ';
    }
    var lost = (CORNER[from] || '') + (CORNER[to] || '');
    return {
      board: board, white: !pos.white,
      castling: lost ? pos.castling.split('').filter(function (c) { return lost.indexOf(c) < 0; }).join('') : pos.castling,
      ep: pawn && Math.abs(to - from) === 16 ? (from + to) / 2 : -1,
      half: pawn || taken !== ' ' ? 0 : pos.half + 1, full: pos.full + (pos.white ? 0 : 1)
    };
  }

  /** Position after a move; the given position is not changed. */
  function play(pos, move) { return make(pos, square(move.slice(0, 2)), square(move.slice(2, 4)), move[4] || ''); }

  /** All legal moves of the side to move. An empty list means checkmate or stalemate. */
  function legalMoves(pos) {
    var out = [];
    candidates(pos).forEach(function (m) {
      var after = make(pos, m[0], m[1], m[2]), king = after.board.indexOf(pos.white ? 'K' : 'k');
      if (king < 0 || !attacked(after.board, king, !pos.white)) out.push(name(m[0]) + name(m[1]) + m[2]);
    });
    return out;
  }

  return { fromFen: fromFen, toFen: toFen, legalMoves: legalMoves, play: play, inCheck: inCheck, attacked: attacked, square: square, name: name };
})();
