(ns core-test
  (:require [clojure.test       :refer [deftest is testing run-tests]]
            [vtt.core           :refer [format-timestamp cues->vtt]]
            [vtt.parser         :refer [parse-timestamp parse-vtt]]
            [whisper.core      :refer [detect-format parse-json-str]]
            [transcript.shift  :refer [shift-cues]]))

;; ---------------------------------------------------------------------------
;; format-timestamp
;; ---------------------------------------------------------------------------

(deftest test-format-timestamp
  (testing "zero"
    (is (= "00:00:00.000" (format-timestamp 0))))
  (testing "sub-second"
    (is (= "00:00:00.018" (format-timestamp 0.018))))
  (testing "seconds"
    (is (= "00:00:03.138" (format-timestamp 3.138))))
  (testing "minutes"
    (is (= "00:01:03.500" (format-timestamp 63.5))))
  (testing "hours"
    (is (= "01:01:01.500" (format-timestamp 3661.5))))
  (testing "rounding — no float drift"
    (is (= "00:00:03.140" (format-timestamp 3.14))))
  (testing "large value"
    (is (= "23:19:22.000" (format-timestamp 83962.0)))))

;; ---------------------------------------------------------------------------
;; parse-timestamp
;; ---------------------------------------------------------------------------

(deftest test-parse-timestamp
  (testing "full HH:MM:SS.mmm"
    (is (= 3661.5 (parse-timestamp "01:01:01.500"))))
  (testing "MM:SS.mmm (no hours)"
    (is (= 63.5 (parse-timestamp "01:03.500"))))
  (testing "sub-second"
    (is (= 0.018 (parse-timestamp "00:00:00.018"))))
  (testing "millisecond padding — 1 digit"
    (is (= 0.5 (parse-timestamp "00:00:00.5"))))
  (testing "millisecond padding — 2 digits"
    (is (= 0.54 (parse-timestamp "00:00:00.54"))))
  (testing "invalid — bad minutes"
    (is (nil? (parse-timestamp "00:99:00.000"))))
  (testing "invalid — bad seconds"
    (is (nil? (parse-timestamp "00:00:99.000"))))
  (testing "invalid — garbage"
    (is (nil? (parse-timestamp "not-a-timestamp"))))
  (testing "nil input"
    (is (nil? (parse-timestamp nil)))))

;; ---------------------------------------------------------------------------
;; parse-vtt round-trip
;; ---------------------------------------------------------------------------

(def ^:private sample-vtt
  "WEBVTT\n\n00:00:00.000 --> 00:00:03.360\nFirst cue.\n\n00:00:03.860 --> 00:00:07.620\nSecond cue.\n\n00:00:08.140 --> 00:00:12.100\nThird cue.\n")

(deftest test-parse-vtt
  (testing "parses cue count"
    (let [{:keys [cues]} (parse-vtt sample-vtt)]
      (is (= 3 (count cues)))))
  (testing "parses start/end"
    (let [{:keys [cues]} (parse-vtt sample-vtt)]
      (is (= 0.0   (:start (first cues))))
      (is (= 3.36  (:end   (first cues))))))
  (testing "parses text"
    (let [{:keys [cues]} (parse-vtt sample-vtt)]
      (is (= "First cue."  (:text (first cues))))
      (is (= "Third cue."  (:text (last  cues))))))
  (testing "NOTE blocks are ignored"
    (let [vtt   "WEBVTT\n\nNOTE this is a comment\n\n00:00:01.000 --> 00:00:02.000\nReal cue.\n"
          {:keys [cues]} (parse-vtt vtt)]
      (is (= 1 (count cues)))))
  (testing "multi-line cue text"
    (let [vtt   "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nLine one.\nLine two.\n"
          {:keys [cues]} (parse-vtt vtt)]
      (is (= "Line one.\nLine two." (:text (first cues))))))
  (testing "cues->vtt round-trip"
    (let [{:keys [cues]} (parse-vtt sample-vtt)
          reparsed       (parse-vtt (cues->vtt cues))]
      (is (= (count cues) (count (:cues reparsed))))
      (is (= (:text (first cues)) (:text (first (:cues reparsed))))))))

;; ---------------------------------------------------------------------------
;; JSON detection and parsing
;; ---------------------------------------------------------------------------

(def ^:private whisper-fixture
  {:task "transcribe" :language "en" :duration 10.0
   :text "Hello world."
   :segments [{:id 0 :start 0.0 :end 3.0 :text " Hello world."}]})

(def ^:private auphonic-fixture
  [{:start 0.018 :end 3.138 :text "Hello world." :confidence 1.0}
   {:start 3.5   :end 6.0   :text "Second line." :confidence 1.0}])

(deftest test-detect-format
  (is (= :whisper  (detect-format whisper-fixture)))
  (is (= :auphonic (detect-format auphonic-fixture)))
  (is (= :unknown  (detect-format {:random "data"})))
  (is (= :unknown  (detect-format "not a map or vector"))))

(deftest test-parse-json-str
  (testing "whisper JSON"
    (let [result (parse-json-str "{\"task\":\"transcribe\",\"language\":\"en\",\"duration\":10.0,\"text\":\"Hello.\",\"segments\":[{\"id\":0,\"start\":0.0,\"end\":3.0,\"text\":\" Hello.\"}]}")]
      (is (= :whisper (:format result)))
      (is (= 1 (count (:cues result))))
      (is (= 0.0 (:start (first (:cues result)))))
      (is (= "Hello." (:text (first (:cues result)))))))
  (testing "auphonic JSON"
    (let [result (parse-json-str "[{\"start\":0.018,\"end\":3.138,\"text\":\"Hello.\",\"confidence\":1.0}]")]
      (is (= :auphonic (:format result)))
      (is (= 1 (count (:cues result))))
      (is (= 0.018 (:start (first (:cues result)))))))
  (testing "invalid JSON"
    (is (contains? (parse-json-str "not json {{{") :error)))
  (testing "unrecognised shape"
    (is (contains? (parse-json-str "{\"foo\":\"bar\"}") :error))))

;; ---------------------------------------------------------------------------
;; Speaker tags (Auphonic diarization)
;; ---------------------------------------------------------------------------

(def ^:private auphonic-with-speaker-fixture
  "[{\"start\":11.375,\"end\":16.235,\"text\":\"Hello, friends.\",\"speaker\":\"Chris\",\"track\":0}]")

(deftest test-auphonic-speaker-parsing
  (testing "parses speaker from Auphonic JSON"
    (let [result (parse-json-str auphonic-with-speaker-fixture)]
      (is (= :auphonic (:format result)))
      (is (= 1 (count (:cues result))))
      (is (= "Chris" (:speaker (first (:cues result)))))))

  (testing "speaker is nil when not present"
    (let [result (parse-json-str "[{\"start\":0,\"end\":3,\"text\":\"Hello.\"}]")]
      (is (nil? (:speaker (first (:cues result))))))))

(deftest test-cues->vtt-with-speaker
  (testing "renders speaker as voice annotation"
    (let [cues [{:start 0 :end 3 :text "Hello" :speaker "Chris"}]
          vtt  (cues->vtt cues)]
      (is (re-find #"<v Chris>Hello" vtt))))

  (testing "renders cue without speaker normally"
    (let [cues [{:start 0 :end 3 :text "Hello"}]
          vtt  (cues->vtt cues)]
      (is (not (re-find #"<v " vtt)))
      (is (re-find #"Hello" vtt))))

  (testing "multiple speakers"
    (let [cues [{:start 0 :end 3 :text "Hi" :speaker "Alice"}
                {:start 3 :end 6 :text "Hey" :speaker "Bob"}]
          vtt  (cues->vtt cues)]
      (is (re-find #"<v Alice>Hi" vtt))
      (is (re-find #"<v Bob>Hey" vtt)))))

(deftest test-shift-preserves-speaker
  (testing "shift-cues preserves speaker field"
    (let [cues [{:start 0 :end 3 :text "Hi" :speaker "Chris"}]
          shifted (shift-cues 30.0 cues)]
      (is (= "Chris" (:speaker (first shifted))))
      (is (= 30.0 (:start (first shifted))))
      (is (= 33.0 (:end (first shifted)))))))

;; ---------------------------------------------------------------------------
;; shift-cues
;; ---------------------------------------------------------------------------

(deftest test-shift-cues
  (let [cues [{:start 0.0  :end 3.0  :text "First"}
              {:start 5.0  :end 8.0  :text "Second"}
              {:start 10.0 :end 15.0 :text "Third"}]]
    (testing "shifts start and end"
      (let [shifted (shift-cues 30.0 cues)]
        (is (= 30.0 (:start (first shifted))))
        (is (= 33.0 (:end   (first shifted))))))
    (testing "shifts all cues"
      (let [shifted (shift-cues 30.0 cues)]
        (is (= 3 (count shifted)))
        (is (= 45.0 (:end (last shifted))))))
    (testing "text is preserved"
      (let [shifted (shift-cues 30.0 cues)]
        (is (= "Second" (:text (second shifted))))))
    (testing "input is not mutated"
      (shift-cues 30.0 cues)
      (is (= 0.0 (:start (first cues)))))
    (testing "zero offset is identity"
      (is (= cues (shift-cues 0.0 cues))))
    (testing "fractional offset"
      (let [shifted (shift-cues 30.5 cues)]
        (is (= 30.5 (:start (first shifted))))))))

;; ---------------------------------------------------------------------------
;; Run all tests
;; ---------------------------------------------------------------------------

(run-tests)
