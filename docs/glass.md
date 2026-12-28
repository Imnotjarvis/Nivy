# The glass look

An experiment, on its own branch. The branch has the first version, which makes the whole app glass.
The direction to build next is below: it's drawn in mock-ups, not in the app yet.

## The direction: glass only for what floats

After how iOS 26 and 27 do it. The first version looked grey and cloudy for three reasons: a
see-through panel over a page darkened by 60%, one even line around it, and glass on the pages
themselves, where it reads as another grey.

- **What's glass:** the bottom bar, the menus and the dialogs. The page, the cards, the chips and
  the buttons look as they do without glass, and the + stays in the solid accent.
- **Its fill is nearly solid.** What's behind is blurred, then its lightness is held in a narrow
  band, so only a hint of its color comes through and text reads over anything.
- **Its edge is what looks like glass:** a bright line inside it, a glow fading in from the line, a
  hairline of shade around it and a wide, soft shadow.
- **The page isn't darkened behind a menu.** Behind a dialog it is, by less than now.
- **A dialog keeps 8 dp from the screen's edges**, with all its corners round.
- **The list fades out under the bar**, from just above it, instead of running into its ends.
- **Corners follow the corner radius setting**, as everything does.

| | Light | Dark |
|---|---|---|
| A menu's or a dialog's fill | about `#F2F2F2` | about `#232324` |
| Bright line, 1 dp | white | white at 36% |
| Glow, 7 dp | white at 75% | white at 10% |
| Hairline, 0.5 dp | black at 16% | black at 90% |
| A menu's shadow, 6 dp down | black at 28% | black at 60% |
| The page behind a dialog | 20% darker | 45% darker |

Measured on the mock-ups, in light, dark and minimal colors: text is at 4.7:1 or more, and the bar's
icons at 3.1:1 or more.

## Before it's built

- The bright line is a ring, which the design rules leave out: glass would be the exception.
- Blurring takes Android 12. Before it, the same fill, edge and shadow, solid.
- A dialog's text that scrolls has to fade out above its buttons, as there's no solid color to cover
  it with.
- The bend of light at the edges, as on an iPhone, was tried and left out: over flat pages it
  doesn't show.
- It hasn't run on a phone: how smoothly the bar blurs a scrolling list is still to check.
