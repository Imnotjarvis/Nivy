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
| Instructions and the list of parts | 14,746 | 23,075 |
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
- [These twelve](thinking-compared.png) are the same four questions asked three ways: the cheap model with the
  app's limit on its thinking and without it, and the stronger one at its least thinking. They're the second of
  three rounds.
- [These five](after-the-fixes.png) are the cheap model's before and after the last changes to the guidelines,
  with a question it hadn't been asked. The part on the two slips says what changed.
- Sending, the + for a new chat, saving a chat and the What's sent page aren't built.

## How a cheap model did

It was asked four chats, 11 questions in all, nine times over, for 8.4 US cents: under a tenth of a cent a
question, and 3 to 34 seconds each.

- The first time it wrote its messages in shapes of its own. Once the guidelines showed the exact lines, all 88
  replies held.
- The guidelines changed four times on the way. The last two rounds, 22 replies, were asked with them as they were
  then, and checked claim by claim against the totals: every amount shown was right, and one sentence was left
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
  for this maker's models the limit only picks a level.

## How much thinking is worth it

The four questions the cheap model was weakest at, asked three times over each way: 36 answers. Six reviewers
each ranked one round's three answers to every question, without being told whose they were, 24 rankings in all.

| | Cheap, thinking limited | Cheap, no limit | Stronger, least thinking |
| --- | --- | --- | --- |
| Ranked first, second, last | 8, 8, 8 | 12, 5, 7 | 4, 11, 9 |
| Cost of an answer | 0.09 US cents | 0.20 US cents | 1.0 US cent |
| Time, average and longest | 16 and 28 seconds | 37 and 71 seconds | 4 and 6 seconds |
| Thinking, on average | 1,938 tokens | 5,028 tokens | 115 tokens |

- Every amount shown was right in the 24 new answers, as in the limited ones before.
- Most rankings were close. Without the limit the cheap model did better on food and on the year, and worse on
  both laptop questions.
- The stronger model at its least thinking is the only one quick enough to feel like a chat, and ranked lowest.
- Two slips have nothing to do with thinking. The next part settles them.
- Without the limit the most it thought was 9,537 tokens, so the 16,000 the app allows an answer were enough.

## The two slips, settled

The cheap model was asked 18 more times with its thinking limited, for 1.9 US cents, while the guidelines changed.

- An id written `figures.buckets.finished` instead of `buckets.finished` lost its sentence. The phone now reads
  both, and the guidelines ask for the short one. The comparison's pictures are from before, as they were ranked.
- "150 more aside every month for it" came out as 10, 3.8 or 1.9 months to the laptop, by what else was counted.
  The guidelines now say to count that amount alone first, and what's already saved as a reason after it. All four
  answers since say 10 months, and a new question of the same kind, on a bike, came out right too.
- The new words first moved other answers: one on whether the laptop can be bought led with saving, not with the
  balance, and some panels counted the purchase itself, down to 0.00. Two more lines settled those.
- One reply of the 18 couldn't be read, for a missing quote, the first since the guidelines showed the exact
  lines. The app would have to ask again when that happens, and it isn't built.
- The guidelines as they are here have been asked with once, on the bike, and one line, that a panel of Nivy's
  always has its finding, came after that. The other answers in `openrouter-fixed` are from one or two versions
  before.

## Where things are

All under `feature/insights/src/test`:

- `java/com/nivy/insights/a2ui/NivyCatalog.kt`: the parts, and what the model is told of each.
- `resources/a2ui/guidelines.md`: the design guidelines the model gets.
- `java/com/nivy/insights/a2ui/ChatSession.kt`: the chat, and how a follow-up changes an earlier panel.
- `resources/a2ui/*.jsonl` and `resources/a2ui/replies`: the replies drawn, the cheap model's in `openrouter`,
  and after the last changes in `openrouter-fixed`, the stronger one's in `openrouter-strong`, and the two
  thinking settings' in `openrouter-unlimited` and `openrouter-least`.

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
