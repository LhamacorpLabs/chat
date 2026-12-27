// Reads a fetch response into a Buffer, reporting each new whole percent.
// Stays silent when the server sends no Content-Length.
/**
 * @param {{ headers: Headers, body: any }} response
 * @param {(percent: number) => void} onPercent
 */
async function readWithProgress(response, onPercent) {
	const total = Number(response.headers.get('content-length')) || 0;
	const chunks = [];
	let received = 0;
	let last = 0;

	for await (const chunk of response.body) {
		chunks.push(chunk);
		received += chunk.length;
		if (!total) continue;
		const percent = Math.min(100, Math.floor((received / total) * 100));
		if (percent > last) {
			last = percent;
			onPercent(percent);
		}
	}

	return Buffer.concat(chunks);
}

module.exports = { readWithProgress };
