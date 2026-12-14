package com.designstudio.mobile.ui.adapter;

import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import com.designstudio.mobile.util.StudioRules;
import com.google.gson.*;
import java.util.Set;
import java.util.function.Consumer;

public class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.Row> {
  private final JsonArray orders;
  private final Set<String> selected;
  private final Consumer<String> open;

  public OrderAdapter(JsonArray orders, Set<String> selected, Consumer<String> open) {
    this.orders = orders;
    this.selected = selected;
    this.open = open;
  }

  static class Row extends RecyclerView.ViewHolder {
    CheckBox mark;
    TextView title;

    Row(LinearLayout view) {
      super(view);
      mark = new CheckBox(view.getContext());
      title = new TextView(view.getContext());
      view.setGravity(Gravity.CENTER_VERTICAL);
      view.addView(mark);
      view.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
      title.setPadding(12, 18, 8, 18);
    }
  }

  public Row onCreateViewHolder(ViewGroup parent, int type) {
    return new Row(new LinearLayout(parent.getContext()));
  }

  public void onBindViewHolder(Row row, int pos) {
    JsonObject o = orders.get(pos).getAsJsonObject();
    String id = o.get("id").getAsString();
    row.title.setText(
        o.get("title").getAsString()
            + "\n"
            + StudioRules.status(o.get("status").getAsString())
            + " · "
            + o.get("price")
            + " ₽"
            + (o.get("archived").getAsBoolean() ? " · Архив" : ""));
    row.itemView.setOnClickListener(v -> open.accept(id));
    row.mark.setVisibility(selected == null ? View.GONE : View.VISIBLE);
    row.mark.setOnCheckedChangeListener(null);
    if (selected != null) {
      row.mark.setContentDescription("Выбрать " + o.get("title").getAsString());
      row.mark.setChecked(selected.contains(id));
      row.mark.setOnCheckedChangeListener(
          (v, on) -> {
            if (on) selected.add(id);
            else selected.remove(id);
          });
    }
  }

  public int getItemCount() {
    return orders.size();
  }
}
