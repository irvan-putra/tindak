package com.vanipy.tindak;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.widget.*;
import android.view.View;
/** Explicit browser links only. No auto-opening, phone numbers or custom schemes. */
final class ReminderLinks {
 private ReminderLinks() {}

 /** Only a web address with a host may become tappable: never tel:, mailto: or a custom scheme. */
 static boolean isTappable(String url) {
  Uri u = Uri.parse(url);
  String scheme = u.getScheme();
  if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return false;
  String host = u.getHost();
  return host != null && !host.isEmpty();
 }

 static void apply(TextView view, String text) {
  SpannableString value = new SpannableString(text == null ? "" : text);
  Linkify.addLinks(value, Linkify.WEB_URLS);
  keepOnlyTappableLinks(value);
  view.setText(value); view.setTextIsSelectable(true);
  view.setLinkTextColor(Color.rgb(125,211,252));
  view.setMovementMethod(LinkMovementMethod.getInstance());
 }

 /**
  * Rebuilds the spans so only a web address with a host stays tappable.
  * Linkify supplies http for a bare domain; a span of any other shape is
  * dropped rather than given a browser intent, which is what keeps a reminder
  * from opening a dialer or a mail composer.
  */
 static void keepOnlyTappableLinks(Spannable value) {
  for (URLSpan span : value.getSpans(0, value.length(), URLSpan.class)) {
   String url = span.getURL(); int start = value.getSpanStart(span), end = value.getSpanEnd(span);
   value.removeSpan(span);
   if (!isTappable(url)) continue;
   value.setSpan(new URLSpan(url) {
    @Override public void onClick(View v) {
     try { v.getContext().startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(getURL())).addCategory(Intent.CATEGORY_BROWSABLE)); }
     catch(ActivityNotFoundException|SecurityException e) { Toast.makeText(v.getContext(),"No browser available for this link",Toast.LENGTH_LONG).show(); }
    }
   },start,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
 }
}
