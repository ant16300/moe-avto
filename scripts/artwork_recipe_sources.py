"""Select exactly the staged candidates referenced by review recipes."""
import json

def select_recipe_rows(rows, recipes):
    """Preserve original candidate order and reject missing/ambiguous sources."""
    wanted = {recipe["source"] for recipe in recipes}
    if not wanted or any(not isinstance(s,str) or not s for s in wanted):
        raise ValueError("No valid recipe sources")
    result = []
    seen = set()
    for row in rows:
        source = row.get("source")
        if row.get("status") != "candidate" or source not in wanted:
            continue
        if source in seen:
            raise ValueError("Duplicate candidate for recipe: " + source)
        seen.add(source)
        result.append(row)
    if wanted != seen:
        raise ValueError("Missing recipe candidates: " + ", ".join(sorted(wanted-seen)))
    return result

def load_recipes(paths):
    return [json.loads(path.read_text(encoding="utf-8")) for path in paths]
