(ns vtt.core
  (:require [clojure.string :as str]))

;; ---------------------------------------------------------------------------
;; Timestamp formatting
;; Pure calculation: float seconds → "HH:MM:SS.mmm"
;; ---------------------------------------------------------------------------

(defn- lpad [n width]
  (let [s (str n)]
    (if (>= (count s) width)
      s
      (str (apply str (repeat (- width (count s)) \0)) s))))

(defn format-timestamp
  "Converts float seconds to a WebVTT timestamp string.
   e.g. 3661.5 → \"01:01:01.500\"
   Uses rounding to avoid float drift (e.g. 3.1400000001)."
  [seconds]
  (let [total-ms (Math/round (* (double seconds) 1000.0))
        ms       (mod total-ms 1000)
        total-s  (quot total-ms 1000)
        secs     (mod total-s 60)
        total-m  (quot total-s 60)
        mins     (mod total-m 60)
        hours    (quot total-m 60)]
    (str (lpad hours 2) ":"
         (lpad mins  2) ":"
         (lpad secs  2) "."
         (lpad ms    3))))

;; ---------------------------------------------------------------------------
;; VTT serialization
;; Pure calculations: cue maps → WebVTT string
;; A cue is {:start float :end float :text string :speaker (optional string)}
;; ---------------------------------------------------------------------------

(defn cue->block
  "Renders a single cue map to a VTT cue block string.
   Includes speaker voice annotation if :speaker key present."
  [{:keys [start end text speaker]}]
  (let [text (str/trim text)
        text (if speaker
               (str "<v " speaker ">" text)
               text)]
    (str (format-timestamp start)
         " --> "
         (format-timestamp end)
         "\n"
         text)))

(defn cues->vtt
  "Renders a sequence of cue maps to a complete WebVTT string."
  [cues]
  (str "WEBVTT\n\n"
       (->> cues
            (map cue->block)
            (str/join "\n\n"))
       "\n"))
