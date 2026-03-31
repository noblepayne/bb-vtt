(ns vtt.parser
  (:require [clojure.string :as str]))

;; ---------------------------------------------------------------------------
;; Timestamp parser
;; Pure calculation: string → float seconds, or nil if invalid.
;; Spec: https://www.w3.org/TR/webvtt1/#collect-a-webvtt-timestamp
;; ---------------------------------------------------------------------------

(def ^:private ts-re
  #"^(?:(\d{1,2}):)?(\d{2}):(\d{2})(?:\.(\d{1,3}))?$")

(defn parse-timestamp
  "Parses a WebVTT timestamp string to float seconds, or nil if invalid."
  [s]
  (when-let [[_ h m sec ms] (re-matches ts-re (str/trim (or s "")))]
    (let [hours  (if h (parse-long h) 0)
          mins   (parse-long m)
          secs   (parse-long sec)
          ;; Pad ms to 3 digits: "5" → 500ms, "54" → 540ms, "543" → 543ms
          millis (if ms (parse-long (str ms (subs "000" (count ms)))) 0)]
      (when (and (<= mins 59) (<= secs 59))
        (+ (* hours 3600.0)
           (* mins   60.0)
           secs
           (/ millis 1000.0))))))

;; ---------------------------------------------------------------------------
;; Timing line parser
;; Returns [start end] floats or nil.
;; Strips cue settings (position/size/align etc.) from the end of the line.
;; ---------------------------------------------------------------------------

(defn- parse-timing-line [line]
  (when (str/includes? line "-->")
    (let [parts (str/split line #"\s*-->\s*" 2)]
      (when (= 2 (count parts))
        (let [start (parse-timestamp (first parts))
              ;; End timestamp is the first whitespace-delimited token
              ;; (anything after is cue settings we don't need)
              end   (parse-timestamp (first (str/split (second parts) #"\s+" 2)))]
          (when (and start end (> end start))
            [start end]))))))

;; ---------------------------------------------------------------------------
;; Line-by-line state machine
;;
;; State map:
;;   :block  — :none | :header | :cue | :note
;;   :cues   — accumulated complete cues
;;   :cue    — in-progress cue {:start :end :text :id} or nil
;;   :prev   — previous line (used for cue id detection)
;; ---------------------------------------------------------------------------

(defn- commit-cue
  "Moves the in-progress cue onto :cues, trimming text. No-op if no cue."
  [state]
  (if-let [cue (:cue state)]
    (-> state
        (update :cues conj (update cue :text str/trim))
        (assoc  :cue nil))
    state))

(defn- step
  "Pure state transition: state × line → state."
  [state line]
  (let [{:keys [block prev]} state
        blank? (str/blank? line)
        timing (when-not blank? (parse-timing-line line))]
    (->
     (cond
        ;; Blank line — commit any pending cue, reset block
       blank?
       (-> state commit-cue (assoc :block :none))

        ;; First line: must be WEBVTT header
       (and (= :none block) (str/starts-with? line "WEBVTT"))
       (assoc state :block :header)

        ;; NOTE blocks — skip content
       (and (= :none block) (str/starts-with? line "NOTE"))
       (assoc state :block :note)

        ;; Skip NOTE content
       (= :note block)
       state

        ;; Timing line — commit any previous cue, start a new one
       timing
       (let [[start end] timing]
         (-> state
             commit-cue
             (assoc :block :cue
                    :cue  {:start start
                           :end   end
                           :text  ""
                           :id    prev})))

        ;; Inside a cue — accumulate text lines
       (= :cue block)
       (update-in state [:cue :text]
                  #(str % (if (seq %) "\n" "") line))

        ;; Header metadata or cue id candidates — ignore for now
       :else state)

      ;; Always track previous line for cue id detection
     (assoc :prev line))))

;; ---------------------------------------------------------------------------
;; Public API
;; ---------------------------------------------------------------------------

(defn parse-vtt
  "Parses a WebVTT string into {:cues [{:start :end :text :id}]}.
   Returns {:error string} on failure."
  [vtt-str]
  (try
    (let [lines  (str/split-lines vtt-str)
          final  (-> (reduce step
                             {:block :none :cues [] :cue nil :prev ""}
                             lines)
                     commit-cue)]
      {:cues (:cues final)})
    (catch Exception e
      {:error (str "Failed to parse VTT: " (.getMessage e))})))
