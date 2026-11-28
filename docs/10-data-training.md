# Data and model training: the dataset is the moat

No public dataset covers taped tennis balls on green turf under floodlights from 5 synced phones. Building it is the hardest and most valuable part of the project.

1. **Record before you build.** Film 20–30 real matches at 2–3 different turfs with 4–5 synced phones (day and night, different ball colours). Use the open-source RecSync Android app for synced recording at first.
2. **Label smart, not hard.** Run a pre-trained TrackNet over the footage, then fix its mistakes in CVAT or Label Studio. Label ball centres per frame, bounces, bat contacts, catches, and the true decision for every delivery.
3. **Get ground truth for decisions.** For each recorded match, have 2 people independently mark every call from the slow-motion footage. Where they disagree, that delivery becomes a hard test case.
4. **Train small, test on unseen turfs.** Train ball and pose models on some turfs, and always test on turfs the model has never seen. That is the real-world condition.
5. **Close the loop in production.** Every review and every manual override (with consent) becomes a labelled hard example for the next model version.

## Metrics to track from day one

- Ball detection recall and precision per camera, split by day / night and ball colour.
- Bounce-time error (frames) and bounce-position error (cm) against labels.
- Per call type: agreement with the human ground truth, and especially the **false OUT rate** (giving a batter out wrongly hurts trust the most).
- Setup time and how often a match drops to reduced mode.
