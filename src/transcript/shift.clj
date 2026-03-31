(ns transcript.shift)

;; ---------------------------------------------------------------------------
;; Cue time-shifting — pure calculations, no I/O.
;;
;; Current model: single fixed offset applied to every cue.
;; Use case: pre-roll dynamic ad of known max length shifts the entire
;; transcript forward by `offset` seconds.
;;
;; The seam for future multi-breakpoint logic is clearly marked below.
;; ---------------------------------------------------------------------------

(defn shift-cue
  "Shifts a single cue's :start and :end by `offset` seconds.
   Returns a new map; input is not modified."
  [offset cue]
  (-> cue
      (update :start + offset)
      (update :end   + offset)))

(defn shift-cues
  "Shifts every cue in `cues` by a fixed `offset` in seconds.
   Returns a new vector of cue maps; input is not modified."
  [offset cues]
  (mapv (partial shift-cue offset) cues))

;; ---------------------------------------------------------------------------
;; Future: multi-breakpoint model
;;
;; When you know each ad break's position and duration, replace shift-cues
;; with this pattern (call sites in core.clj won't change — same signature
;; if you keep a single `offset` overload):
;;
;; A break is {:at float :duration float}
;; breaks must be sorted by :at ascending
;;
;; (defn- cumulative-offset
;;   "Sum durations of all breaks that occur at or before `t`."
;;   [breaks t]
;;   (->> breaks
;;        (filter #(<= (:at %) t))
;;        (map :duration)
;;        (reduce + 0.0)))
;;
;; (defn shift-cue-multi [breaks cue]
;;   (let [start-off (cumulative-offset breaks (:start cue))
;;         end-off   (cumulative-offset breaks (:end cue))]
;;     (-> cue
;;         (update :start + start-off)
;;         (update :end   + end-off))))
;;
;; (defn shift-cues-multi [breaks cues]
;;   (mapv (partial shift-cue-multi breaks) cues))
;; ---------------------------------------------------------------------------
