# Plan: messaging that can be trusted

- A confirmed message is saved, and reaches every device: live, or on its next sync.
- Every device shows the same order.
- Any backend can stop at any time without losing a confirmed message.
- Notifications follow the same rules as today.

It works with one ordinary, shared MongoDB: no replica set, no transactions, no server settings to change.
Messages start empty, in a new collection. There is no migration and no support for older clients.

## How it works

MongoDB is the truth. MQTT only makes changes arrive sooner, so losing an MQTT message does no harm.

### One log per chat

Everything that happens in a chat is an entry in one append-only collection, `chat_log`, numbered 1, 2, 3...
per chat (`n`). There are two kinds:

| Entry | Fields |
|---|---|
| Message | `id`, `chatId`, `n`, `userId`, `text` (encrypted), `reactions`, `createdAt` |
| Change | `chatId`, `n`, `changes`: the id of a message that was deleted or reacted to |

**Adding an entry:** read the chat's last `n`, insert with `n + 1`. A unique index on `{chatId, n}` rejects
the insert if another backend was faster; then read again and retry. One insert is atomic, so a number is
visible exactly when its entry is saved, numbers have no gaps, and none is ever reused.

- **Send:** add a message entry. Its `n` sets the display order and never changes.
- **Delete or react:** update the message (one atomic update), then add a change entry that points to it.
- **Then, for all of them:** raise `Chat.version` to `n` (`$max`; also `lastMessageAt` for a new message),
  answer, and publish the message to MQTT without waiting for the broker. A new message schedules the push.

`Chat.version` only tells clients that there is something to fetch. The log is what counts.

The message `id` is a UUID made by the sending device. Sending one that is already saved adds nothing: it
finishes the chat update and returns the saved message, without a second push. If it belongs to another user
or chat, the answer is 409. If a backend dies before answering, the device repeats the request, and repeating
a send, delete or reaction is always safe.

Log writes ask MongoDB to confirm only once they are in its journal on disk (`j: true`, set by the client for
these writes), so a confirmed message also survives a MongoDB crash.

A message sent to clients carries `version`: the last `n` known *before* its content was read. A higher
`version` is therefore never older content.

### API

| Request | Answer |
|---|---|
| `GET /api/chats` | As today, plus each chat's `version` |
| `GET .../messages?before=<n>` | A page of messages, `hasMore`, `version` |
| `GET .../messages/changes?after=<version>` | The messages named by up to 200 later entries, `hasMore`, `version` |

Here `version` is the chat's last `n`, read before the messages, so a client can't skip a change.

### Client

One `ChatSync` object per open chat. It holds the messages and a `position`: the version it is complete up to.

- Anything that arrives is merged by `id`, the highest `version` wins, and the list is sorted by `n`.
- A live change numbered `position + 1` moves `position` up. A higher one means something was missed: sync.
- **Sync** asks for the changes after `position`, and moves `position` only if that worked.
- It syncs when the broker confirms the subscription, on focus, and when the 10-second chat list refresh
  shows a higher `version`.
- If there are more than 200 changes, it starts again from the newest page.
- Changes to messages older than the loaded ones are ignored; they come when scrolling up.
- Switching chats throws the object away, along with any late answers.

The chat list refresh is the safety net, so it must never give up: it keeps trying until the user signs out.

## Notifications

Mute, hidden previews, "already read" and "active on another device" stay as they are. Their data is in
MongoDB, so they work with any number of backends.

- Only a new message from someone else notifies, once. Deletes, reactions and repeats never do.
- A chat is marked as read up to the newest message the device really has, and only when it was seen.

## Work

### Backend

- [ ] `Chat`, `Message` and their responses: the fields above. `Message` moves to the `chat_log` collection;
      the old `messages` collection stays untouched.
- [ ] `ChatLog`: add an entry with retry, and read entries after `n`. The only place that hands out numbers.
- [ ] `MessageService`: send, delete, react, page and `changes`.
- [ ] Unique index `{chatId, n}`. Correct numbering depends on it, so unlike the other indexes, the backend must
      not start without it.
- [ ] `MessageDecryptionService`: cache by the encrypted text, so no backend shows a deleted message.
- [ ] `MqttConfig`, `MqttPublisherService`: start without the broker, keep trying to connect, never hold up a
      send, and allow more than the default 10 unconfirmed publishes.
- [ ] Remove the `reacts` collection and its classes and endpoints, the chat metadata endpoint, timestamp
      cursors and `ImageMigration`.

### Frontend

- [ ] `lib/chatSync.ts`: `ChatSync`, replacing `lib/messages.ts`.
- [ ] Chat page: use it, and remove the loading, catch-up and reaction polling code.
- [ ] Send: reuse the `id` and uploaded images when retrying. Repeat a failed delete or reaction. Show the message from the server's answer.
- [ ] `mqtt.ts`: `resubscribe: false`, so the subscribed callback waits for the broker. Stay subscribed when
      refreshing the login fails for lack of network.
- [ ] `metadataPolling.ts`: keep going when refreshing the login fails for lack of network.

### Tests

- [ ] Backend, on a real standalone MongoDB: two instances sending at once, repeated `id`s, a delete and a
      reaction at the same time, dying between any two writes, and sending while the broker is down.
- [ ] `ChatSync`: late, repeated and missed changes, failed syncs, switching chats, notifications.
- [ ] In a browser, with two backends: offline device, slow broker, a backend killed while sending, broker
      stopped, waking up offline with an expired login, push with the app closed.

The backend's MongoDB tests are skipped when Docker isn't running, so check that they really ran.

## Hosting

- **MongoDB as it is.** While it is down nothing can be sent, whatever the number of backends; clients catch up
  when it returns.
- **Two or more backends behind a load balancer**, without sticky sessions. The broker's login checks go
  through it too.
- **One broker is enough.** While it is down, focused windows update about every 10 seconds.
- **30 seconds for a backend to stop**, so it can send the pushes it is holding. One that crashes loses those
  pushes (up to 10 seconds' worth), never the messages.
