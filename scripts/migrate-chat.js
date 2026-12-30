// Copies one chat from the old database (chat-server) to the new one (chat), for mongosh.
//
//   mongosh "<connection string>" migrate-chat.js                          lists the old chats
//   CHAT_ID=<id> mongosh "<connection string>" migrate-chat.js             shows what would be copied
//   CHAT_ID=<id> WRITE=yes mongosh "<connection string>" migrate-chat.js   copies it
//
// The old database is only read. Texts and images stay encrypted: their keys come from the chat and
// image ids, which don't change, and from chat_master_key, which must be the same as before.
//
// In the MongoDB shell of Compass: fill in the two settings below, and paste the whole file.

(() => {
const env = typeof process === 'undefined' ? {} : (process.env ?? {});

const chatId = env.CHAT_ID || '';
const write = env.WRITE === 'yes'; // true copies it

const from = db.getSiblingDB('chat-server');
const to = db.getSiblingDB('chat');
const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/gif'];

function listChats() {
	print('Set CHAT_ID (in Compass: chatId) to one of these:');
	from.chats.find().forEach((chat) => {
		const members = chat.members.map((member) => member.name).join(', ');
		print(`  ${chat._id}  "${chat.name}"  ${from.messages.countDocuments({ chatId: chat._id })} messages  (${members})`);
	});
}

// Messages numbered in the order the old app showed them, by id, and the reactions that used to be in a collection of their own.
function convertMessages() {
	const reactions = {};
	from.reacts.find({ chatId }).sort({ createdAt: 1 }).forEach((react) => {
		(reactions[react.messageId] ??= {})[react.userId] = react.type;
	});
	return from.messages.find({ chatId }).sort({ _id: 1 }).toArray().map((message, index) => ({
		_id: message._id,
		chatId,
		n: Long.fromNumber(index + 1),
		userId: message.userId,
		message: message.message,
		reactions: reactions[message._id] ?? {},
		createdAt: message.createdAt
	}));
}

// Base64 text becomes bytes.
function convertImage(image) {
	const type = image.metadata?.ContentType;
	return {
		_id: image._id,
		content: Binary.createFromBase64(image.content, 0),
		contentType: IMAGE_TYPES.includes(type) ? type : 'image/jpeg',
		filename: image.metadata?.filename || 'image',
		createdBy: image.createdBy,
		createdAt: image.createdAt,
		chatId,
		messageId: image.messageId,
		encrypted: image.encrypted === true
	};
}

function check(what, expected, actual) {
	if (expected !== actual) throw new Error(`${what}: expected ${expected}, found ${actual}. The chat was not added; run this again.`);
}

function migrate() {
	const chat = from.chats.findOne({ _id: chatId });
	if (!chat) throw new Error(`There is no chat ${chatId} in the old database`);
	if (to.chats.findOne({ _id: chatId })) throw new Error('This chat is already in the new database, nothing was changed');

	const messages = convertMessages();
	const favorites = from.favorites.find({ chatId }).toArray();
	const readPositions = from.readPositions.find({ chatId }).toArray();
	const images = from.images.countDocuments({ chatId });
	const reacted = messages.filter((message) => Object.keys(message.reactions).length > 0).length;

	print(`"${chat.name}" (${chat.members.map((member) => member.name).join(', ')})`);
	print(`  ${messages.length} messages, ${reacted} of them with reactions`);
	if (messages.length > 0) print(`  from ${messages[0].createdAt.toISOString()} to ${messages.at(-1).createdAt.toISOString()}`);
	print(`  ${images} images, ${favorites.length} favorites, ${readPositions.length} read positions`);

	const memberIds = chat.members.map((member) => member.userId ?? member.id ?? member._id);
	const unlinked = from.images.countDocuments({ createdBy: { $in: memberIds }, chatId: null });
	if (unlinked > 0) print(`  ${unlinked} images by these members were never linked to a message, and are left out`);

	if (!write) {
		print('Nothing was written. Set WRITE=yes (in Compass: write = true) to copy it.');
		return;
	}

	// What an earlier attempt left behind. The chat isn't there, so nobody can have used it.
	const parts = [to.chat_log, to.images, to.favorites, to.readPositions];
	parts.forEach((collection) => collection.deleteMany({ chatId }));

	const writeConcern = { w: 1, j: true };
	if (messages.length > 0) to.chat_log.insertMany(messages, { writeConcern });
	from.images.find({ chatId }).forEach((image) => to.images.insertOne(convertImage(image), { writeConcern }));
	if (favorites.length > 0) to.favorites.insertMany(favorites, { writeConcern });
	if (readPositions.length > 0) to.readPositions.insertMany(readPositions, { writeConcern });

	const last = to.chat_log.find({ chatId }).sort({ n: -1 }).limit(1).toArray()[0];
	check('Messages', messages.length, to.chat_log.countDocuments({ chatId }));
	check('Last number', messages.length, last ? Number(last.n) : 0);
	check('Images', images, to.images.countDocuments({ chatId }));

	// The chat itself comes last, so that nobody sees it half copied.
	to.chats.insertOne({
		...chat,
		lastMessageAt: messages.at(-1)?.createdAt ?? null,
		version: Long.fromNumber(messages.length)
	}, { writeConcern });
	print('Done.');
}

if (chatId) migrate();
else listChats();
})();
