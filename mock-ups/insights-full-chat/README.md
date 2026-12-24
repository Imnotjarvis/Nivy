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
| Instructions and the list of parts | 14,746 | 22,309 |
| Totals | 12,154 | 12,154 |
| Each earlier question and its reply | | 1,100 to 1,400 |

## What's real, and what isn't

- The messages go through Google's A2UI library for Compose (`androidx.a2ui`, 1.0.0-alpha03, on version 0.9 of
  the spec), and the numbers through the app's own placeholder rules.
- The four answers above were written by hand, as samples.
- [These six](answers-from-the-prompt-alone.png) are from a large and a small model, drawn as they came. Each
  was given the instructions, the totals and the chat so far, and nothing else. They weren't asked through
  OpenRouter, whatever the line under them says: that line is part of the page.
- [These four](cheap-model.png) and [these seven](cheap-model-more.png) are from a cheap model asked through
  OpenRouter with the app's own settings, drawn as they came. The next part says how it did.
- [These two](stronger-model.png) are from a stronger model, asked the same way, beside the cheap one's.
- Sending, the + for a new chat, saving a chat and the What's sent page aren't built.

## How a cheap model did

It was asked four chats, 11 questions in all, nine times over, for 8.4 US cents: under a tenth of a cent a
question, and 3 to 34 seconds each.

- The first time it wrote its messages in shapes of its own. Once the guidelines showed the exact lines, all 88
  replies held.
- The guidelines changed four times on the way. The last two rounds, 22 replies, were asked with them as they are
  here, and checked claim by claim against the totals: every amount shown was right, and one sentence was left
  out, for a placeholder that doesn't exist.
- What it's weaker at is the argument. Asked how the year went, it doesn't say that the totals start in July.
  Asked whether food is getting out of hand, it says no, over a panel with three months of four over budget. And
  its laptop panel doesn't show when the 1,500 is reached.

From what it got wrong, the phone now leaves out a panel it can't work out in full, rather than draw it with an
amount missing, and gives a panel to a chart that came without one.

## How a stronger model did

It was asked two of the questions the cheap one was weakest at, once each, with the same guidelines.

- Both replies held, and every amount shown was right.
- Shown both models' answers without being told whose they were, two reviewers picked the stronger one's each
  time: clearly for the laptop, slightly for the year. It says what the totals don't cover, and that the laptop
  is more than December's spending money. It's also longer, with a second laptop panel nobody needed.
- The two cost 18.9 US cents, more than a hundred times the cheap model's, and took 48 and 75 seconds. It
  thought for 7,619 and 12,429 tokens where the app allows 3,200: OpenRouter's
  [page on thinking](https://openrouter.ai/docs/guides/best-practices/reasoning-tokens-providers.md) says that
  for this maker's models the limit only picks a level. Asking for a low level instead hasn't been tried.

## Where things are

All under `feature/insights/src/test`:

- `java/com/nivy/insights/a2ui/NivyCatalog.kt`: the parts, and what the model is told of each.
- `resources/a2ui/guidelines.md`: the design guidelines the model gets.
- `java/com/nivy/insights/a2ui/ChatSession.kt`: the chat, and how a follow-up changes an earlier panel.
- `resources/a2ui/*.jsonl` and `resources/a2ui/replies`: the replies drawn, the cheap model's in `openrouter`
  and the stronger one's in `openrouter-strong`.

The app's own code changes only so that the tests can use its parts: a few functions of `Conversation.kt` are
internal, `QuestionBox` takes its hint, and `PlaceholderWriter` can read a slider.

## Drawing it again

```
./gradlew :feature:insights:testDebugUnitTest --tests 'com.nivy.insights.a2ui.*'
FULL_CHAT_MOTION=1 ./gradlew :feature:insights:testDebugUnitTest --rerun --tests '*FullChatMotionTest*'
```

The pictures come out in `feature/insights/build/reports/paparazzi`, and the instructions in
`feature/insights/build/a2ui`. They aren't recorded as references, so `verifyPaparazziDebug` fails on this branch,
and its commits skip CI.
