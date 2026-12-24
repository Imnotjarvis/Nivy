# Insights as a full chat, a mock-up

What Insights could look like as a chat of several turns, where the model builds each answer from Nivy's own
parts by [A2UI](https://github.com/a2ui-project/a2ui) messages. It's drawn in tests alone: the app on this
branch works as it did, and nothing here is meant to be merged as it is.

![The chat in motion](full-chat.gif)

![Four turns, light](chat-light.png)

Also in [dark](chat-dark.png), [minimal light](chat-minimal-light.png) and
[minimal dark](chat-minimal-dark.png), with [the parts these four answers don't use](other-parts.png).

## How a turn works

1. The question goes with today's totals, the chat so far, and what the last answer's sliders are set to.
2. The model answers with A2UI messages: sentences, and panels made of the parts in the catalog. Where a number
   goes it writes a placeholder, such as `{calc:c.3.avg-set.shopping}`.
3. The phone works out each number and draws the parts. A line it can't work out is left out, as today.
4. A slider changes what's on the page at once, and nothing is sent.
5. A follow-up can change a panel of an earlier answer by sending only what changes. The changed panel comes under
   the new question, and the earlier answer stays as it was given.

## What's sent

In characters, on the sample data. The totals are the same as today's, to the character.

| | Today | Full chat |
| --- | --- | --- |
| Instructions and the list of parts | 14,746 | 21,228 |
| Totals | 12,154 | 12,154 |
| Each earlier question and its reply | | about 1,400 |

## What's real, and what isn't

- The messages go through Google's A2UI library for Compose (`androidx.a2ui`, 1.0.0-alpha03, on version 0.9 of
  the spec), and the numbers through the app's own placeholder rules.
- The four answers above were written by hand, as samples.
- [These six](answers-from-the-prompt-alone.png) are from a large and a small model, drawn as they came. Each
  was given the instructions, the totals and the chat so far, and nothing else. They weren't asked through
  OpenRouter, whatever the line under them says: that line is part of the page.
- Sending, the + for a new chat, saving a chat and the What's sent page aren't built.

## Where things are

All under `feature/insights/src/test`:

- `java/com/nivy/insights/a2ui/NivyCatalog.kt`: the parts, and what the model is told of each.
- `resources/a2ui/guidelines.md`: the design guidelines the model gets.
- `java/com/nivy/insights/a2ui/ChatSession.kt`: the chat, and how a follow-up changes an earlier panel.
- `resources/a2ui/*.jsonl` and `resources/a2ui/replies`: the replies drawn.

The app's own code changes only so that the tests can use its parts: a few functions of `Conversation.kt` are
internal, `QuestionBox` takes its hint, and `PlaceholderWriter` can read a slider.

## Drawing it again

```
./gradlew :feature:insights:testDebugUnitTest --tests 'com.nivy.insights.a2ui.*'
FULL_CHAT_MOTION=1 ./gradlew :feature:insights:testDebugUnitTest --tests '*FullChatMotionTest*'
```

The pictures come out in `feature/insights/build/reports/paparazzi`, and the instructions in
`feature/insights/build/a2ui`. They aren't recorded as references, so `verifyPaparazziDebug` fails on this branch,
and its commits skip CI.
