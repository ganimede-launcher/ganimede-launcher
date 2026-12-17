# Splits "seconds name" lines, longest first, into k groups of about the same time: each onto the lightest so far.
# -v k=n|auto (auto: one per `target` seconds, 1..18) -v sep= between names -v pre= -v post= around a group. No empty group.
{ w[NR] = $1; n[NR] = $2; sum += $1 }
END {
  if (k == "auto") { k = int((sum + target - 1) / target); if (k > 18) k = 18; if (k < 1) k = 1 }
  for (r = 1; r <= NR; r++) { i = 0; for (j = 1; j < k; j++) if (load[j] < load[i]) i = j; load[i] += w[r]; s[i] = s[i] (s[i] == "" ? "" : sep) n[r] }
  for (j = 0; j < k; j++) if (s[j] != "") print pre s[j] post
}
