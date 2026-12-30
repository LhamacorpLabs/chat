# Plan: reliable, ordered messages across devices and backends

Replaces the current contents of PR #186.

## Goals

- A message that was confirmed to the sender reaches every device: live, or on its next successful sync.
- Every device (browser, Electron, mobile) shows the same order.
- Several backends can run at once, and losing one loses no confirmed message.
- Notifications follow the same rules as today.
- As little code and traffic as possible. Compatibility with old clients is **not** a goal.

## Design

MongoDB is the source of truth. MQTT only makes changes arrive sooner, so a lost MQTT message is harmless.

### One counter per chat

`Chat.version` goes up by one, atomically (`$inc`), on every send, delete and reaction.

| Message field | Meaning |
|---|---|
| `id` | UUID created by the sending device. A retry reuses it, so it can't post twice. |
| `seq` | The chat's version when the message was sent. Sets the display order and never changes. |
| `version` | The chat's version when the message last changed. |
| `reactions` | `[{ userId, type, createdAt }]`. Replaces the `reacts` collection. |

Order never depends on a server's clock. Gaps in the numbers are normal (a save can fail after the
counter moved), so nothing may wait for a missing number.

### Writing (any backend)

**Send**
1. If the `id` already exists for this chat and user, link its images again (harmless if already done)
   and return the message. No new publish or push. If it belongs to another chat or user, answer 409.
2. In one update of the chat: `$inc version`, `$max lastMessageAt`. The result is `seq` and `version`.
3. Insert the message. On a duplicate key (two retries at once), do as in step 1.
4. Link images, publish to MQTT in the background, schedule the push, answer with the message.

**Delete and react**
1. `$inc version` on the chat.
2. Update the message in one atomic operation, only where its stored `version` is lower than the new one.
   If another backend got there first, take a new version and try again. This way every state of a
   message has its own version.
3. Publish the full updated message. `lastMessageAt` doesn't change, so nobody is notified.

### Reading

| Endpoint | Returns |
|---|---|
| `GET /api/chats` | As today, plus `version` for each chat |
| `GET /api/chats/{id}/messages?before=<seq>` | A page of messages, `hasMore` and the chat's `version` |
| `GET /api/chats/{id}/messages/changes?after=<version>` | Up to 200 messages changed since then, `hasMore` and the chat's `version` |

The returned `version` is read **before** the messages, so a client can never skip a change.

### Client sync

One `ChatSync` object per open chat holds the messages and a `position` (everything up to it is known).

- **Merge:** by `id`, highest `version` wins, sorted by `seq`. Used for MQTT, sync, older pages and the
  answer to a send.
- **Live change:** always merged. If its version is `position + 1`, `position` moves up. If it's higher,
  something was missed, so sync.
- **Sync:** ask for changes after `position - 20` and merge them, then set `position` to the returned
  `version`. The overlap catches a message that a slower backend saved late. If it fails, `position`
  stays, so the next sync covers the same ground.
- **When to sync:** once the broker confirms the subscription, on focus or visibility, and when the
  existing 10-second chat list refresh shows a `version` above `position`.
- **Too far behind** (`hasMore`): drop the list and load the newest page.
- **Changes to messages older than the loaded ones** are ignored; they arrive when paged in.
- **One sync at a time:** a trigger during a sync causes one more afterwards.
- **Switching chats** disposes the object, and late answers to it are dropped.

## Notifications

The rules stay the same: mute, hidden previews, already read, active on another device. Their data is
already in MongoDB, so they work across backends.

- Only the first arrival of a new message from someone else notifies. Deletes, reactions and repeats don't.
- A sync marks a chat as read only if the user is at the screen. Otherwise the chat list refresh notifies,
  as it does today.
- "Read up to" becomes the latest `createdAt` among the loaded messages, instead of a separate metadata
  request. A message that hasn't arrived yet is no longer marked as read.
- Pushes still wait 10 seconds in the memory of the backend that took the message.

## Work

### 1. Backend

- [ ] `Chat`: add `version`. `ChatRepositoryCustom`: atomic `nextVersion`, with and without `lastMessageAt`.
- [ ] `Message`, `MessageResponse`: add `seq`, `version`, `reactions`. Cut `createdAt` to milliseconds, as MongoDB does.
- [ ] `CreateMessageRequest`: add a required `id` and check that it's a UUID.
- [ ] `MessageService`: send, delete, react, page by `seq`, and `changes`, as above.
- [ ] `MessageController`: add `changes`. Publish deletes and reactions too.
- [ ] Remove `ReactMessageService`, `ReactMessageRepository`, `ReactMessage`, the endpoints that read
      reactions, the chat metadata endpoint and timestamp cursors.
- [ ] `MongoIndexes`: add `{chatId, seq}` (unique) and `{chatId, version}`. Drop the `chatId`+`id` and
      `chatId`+`createdAt` indexes and those on `reacts`.

### 2. Several backends

- [ ] `MessageDecryptionService`: cache by `id` + `version`. Today another backend can show a deleted
      message for up to 5 minutes.
- [ ] `MqttConfig`: start without the broker and keep trying to connect. Today the backend doesn't start.
- [ ] `MqttPublisherService`: publish without waiting for the broker. Today a stuck broker holds up sending.

### 3. Migration

Runs at startup, **before** the server accepts requests, for each chat that has no `version`:

1. Number its messages 1..n in their current order (by `id`), setting `seq` and `version`.
2. Copy its reactions from `reacts` into the messages.
3. Set the chat's `version` to n. This comes last, so an interrupted run starts that chat again.

The `reacts` collection is kept as a backup and dropped in a later release.

### 4. Frontend

- [ ] `lib/chatSync.ts`: the `ChatSync` object, replacing `lib/messages.ts` from the current PR.
- [ ] `lib/stores/mqtt.ts`: `resubscribe: false`, so that the subscribed callback waits for the broker. Keep QoS 1.
- [ ] Chat page: use `ChatSync`. Remove its own loading, catch-up and reaction polling code.
- [ ] Send: create the `id` (`crypto.randomUUID()` needs HTTPS or localhost, so testing over a plain LAN
      address needs a fallback), and reuse it and the uploaded images when retrying the same content. If the
      message turns up through a sync after a timeout, clear the draft.
- [ ] `lib/api/chat.ts`, `lib/types/chat.ts`, `reactionUtils.ts`: follow the new API and drop what is unused.

### 5. Tests

**Backend, against a real MongoDB**
- [ ] Two service instances sending to one chat at the same time: every `seq` is unique, nothing is lost.
- [ ] Same `id` sent twice, one after the other and at the same time: one message, one push.
- [ ] An `id` that belongs to another user or chat: 409.
- [ ] Delete and react to one message at the same time: both survive, each state has its own version.
- [ ] A deleted message read from another instance shows as deleted.
- [ ] Migration: order and reactions kept; an interrupted run and a second run are safe.
- [ ] The backend starts and sends messages while the broker is down.

**Frontend, `ChatSync` with a fake API**
- [ ] Late, repeated and out-of-order changes.
- [ ] A failed sync, then a live message, then a sync: nothing missing.
- [ ] A skipped version, being too far behind, and switching chats while loading.
- [ ] Notifications: once for a new message, never for a delete, reaction or repeat.

**In a browser, with two backends sharing one database and broker**
- [ ] Messages sent while a device is offline.
- [ ] A message sent while the broker is still approving the subscription.
- [ ] One backend killed while messages are being sent.
- [ ] Broker stopped: messages, deletes and reactions still arrive within about 10 seconds in a focused window.
- [ ] Push still arrives with the app closed, and not when the message was already read.

## Release

**Merging to `main` deploys the backend and the frontend by itself**, at the same time. So steps 1 and 2
come before the merge, and the backend must be set to one instance until step 5.

1. Back up MongoDB.
2. Stop **every** old backend. Old and new must not run together: old ones save messages without a `seq`.
3. Merge. **One** new backend starts and runs the migration, and the frontend is deployed.
4. Check that the migration finished, then run the Desktop Release workflow by hand.
5. Scale to two or more backends behind the load balancer. No sticky sessions are needed. The broker's
   auth requests must go through the load balancer too.
6. Give backends at least 30 seconds to stop, so that waiting pushes are sent.

This release has a short downtime. Later ones can replace backends one at a time.

**Going back** means restoring the backup, which loses messages sent since. After step 3, prefer fixing forward.

## Accepted limits

- MongoDB must be reachable. Its own redundancy is a hosting matter.
- With a single broker, an outage means updates about every 10 seconds and no typing indicator.
- A backend that *crashes* can lose the pushes it was holding, up to 10 seconds' worth. The messages are safe.
- If saving fails right after the counter moved, the chat can look unread until the next message or a retry.
- Installed desktop apps don't work properly until they are updated.
- Rate limits are counted per backend, as today.

## Not included

- Outbox, persistent MQTT sessions, MongoDB transactions: the sync already covers what they would add.
- Live updates of favorites between a user's own devices.
