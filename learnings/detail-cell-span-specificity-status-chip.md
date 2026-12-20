# Detail Cell Span Selector Overrides Status Chips

The global `.detail-cell span` rule is more specific than `.status-chip`, so a structured status chip inside a detail cell must re-declare its styling.

## What Happened

In FlightLog Feature-T38 run `Feature-T38-20261220-1023`, Evaluator pass 1 identified that [style.css](../frontend/src/style.css) sets `.detail-cell span { color: #8b978d; font-family: 'DM Mono', monospace; font-size: 9px; text-transform: uppercase; }`, which wins over the global `.status-chip` rule inside `.detail-cell`. The `Health` detail cell in [ResourceDetailView.vue](../frontend/src/features/resources/ResourceDetailView.vue) therefore re-declares `.detail-grid .detail-cell .health-cell .status-chip` color, font, size, and `text-transform: none`, and re-applies the warning and danger colors for the more specific selector. The browser Health-cell checks passed at both viewports.

## Takeaway

When placing a structured status chip or similar span-based component inside a `.detail-cell`, inspect the computed style against the register or list presentation. A broader rule such as `.detail-cell span` can silently alter color, font size, and casing; either override it with a specific selector or avoid the ancestor-dependent selector.

## History

- 2026-12-20 (FlightLog/Feature-T38, run `Feature-T38-20261220-1023`, Evaluator pass 1 discovery): initial.
