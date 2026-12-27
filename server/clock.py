"""The two clocks of a recall: 24 hours to stop the sale, 72 hours to send the stock back.

The strictest class in the CDSCO recall guideline. The app uses the same numbers (web/src/screens/Recalls.tsx).
"""
from datetime import datetime, timedelta

STOP, BACK = timedelta(hours=24), timedelta(hours=72)


def clock(found: datetime, aside: datetime | None, back: datetime | None, now: datetime) -> dict:
    """What must happen next, by when, and what was already late."""
    late = [name for name, at, due in (("stop", aside or back, found + STOP), ("back", back, found + BACK)) if (at or now) > due]
    stage = "done" if back else "back" if aside else "stop"
    due = None if back else found + (BACK if aside else STOP)
    return dict(stage=stage, due=due, late=late, overdue=bool(due and now > due))
