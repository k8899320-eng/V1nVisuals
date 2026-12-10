package com.v1n41k.v1ntools.social;

/**
 * Сжатие голоса IMA ADPCM: 16 бит → 4 бита на отсчёт (в 4 раза меньше трафика).
 * Каждый пакет начинается с состояния кодера, поэтому потеря пакета ничего не ломает.
 */
final class Adpcm {
	private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8};
	private static final int[] STEP = {
			7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97,
			107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724,
			796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026,
			4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500,
			20350, 22385, 24623, 27086, 29794, 32767};

	private int predictor, index;

	private Adpcm() {}

	static Adpcm encoder() { return new Adpcm(); }

	/** Отсчёты → пакет: [predictor 2 байта][index 1 байт][по 4 бита на отсчёт]. */
	byte[] encode(short[] pcm, int n) {
		byte[] out = new byte[3 + (n + 1) / 2];
		out[0] = (byte) (predictor & 0xFF);
		out[1] = (byte) ((predictor >> 8) & 0xFF);
		out[2] = (byte) index;
		for (int i = 0; i < n; i++) {
			int step = STEP[index];
			int diff = pcm[i] - predictor;
			int code = 0;
			if (diff < 0) { code = 8; diff = -diff; }
			int delta = step >> 3;
			if (diff >= step) { code |= 4; diff -= step; delta += step; }
			step >>= 1;
			if (diff >= step) { code |= 2; diff -= step; delta += step; }
			step >>= 1;
			if (diff >= step) { code |= 1; delta += step; }
			predictor += (code & 8) != 0 ? -delta : delta;
			predictor = Math.max(-32768, Math.min(32767, predictor));
			index = Math.max(0, Math.min(88, index + INDEX[code]));
			if ((i & 1) == 0) out[3 + i / 2] = (byte) code;
			else out[3 + i / 2] |= (byte) (code << 4);
		}
		return out;
	}

	/** Пакет → отсчёты. */
	static short[] decode(byte[] in) {
		if (in.length < 3) return new short[0];
		int pred = (short) ((in[0] & 0xFF) | (in[1] << 8));
		int idx = Math.max(0, Math.min(88, in[2]));
		int n = (in.length - 3) * 2;
		short[] out = new short[n];
		for (int i = 0; i < n; i++) {
			int b = in[3 + i / 2] & 0xFF;
			int code = (i & 1) == 0 ? b & 0x0F : b >> 4;
			int step = STEP[idx];
			int delta = step >> 3;
			if ((code & 4) != 0) delta += step;
			if ((code & 2) != 0) delta += step >> 1;
			if ((code & 1) != 0) delta += step >> 2;
			pred += (code & 8) != 0 ? -delta : delta;
			pred = Math.max(-32768, Math.min(32767, pred));
			idx = Math.max(0, Math.min(88, idx + INDEX[code]));
			out[i] = (short) pred;
		}
		return out;
	}
}
