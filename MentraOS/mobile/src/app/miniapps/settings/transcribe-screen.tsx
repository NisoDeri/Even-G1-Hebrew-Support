import CoreModule from "core"
import {useState, useEffect, useRef} from "react"
import {View, ScrollView, Platform, TouchableOpacity, Animated, StyleSheet} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

const COLORS = {
  background: "#1C1C1E",
  card: "#2C2C2E",
  text: "#E8E8E8",
  accent: "#007AFF",
  muted: "#888",
  danger: "#FF3B30",
  border: "#3A3A3C",
}

type Language = "hebrew" | "english" | "auto"

export default function TranscribeScreen() {
  const {goBack} = useNavigationHistory()

  const [isTranscribing, setIsTranscribing] = useState(false)
  const [selectedLanguage, setSelectedLanguage] = useState<Language>("auto")
  const [transcriptText, setTranscriptText] = useState("")
  const [sendToGlasses, setSendToGlasses] = useState(false)

  const scrollViewRef = useRef<ScrollView>(null)
  const pulseAnim = useRef(new Animated.Value(1)).current

  // Pulsing dot animation when transcribing
  useEffect(() => {
    if (isTranscribing) {
      const animation = Animated.loop(
        Animated.sequence([
          Animated.timing(pulseAnim, {
            toValue: 0.3,
            duration: 800,
            useNativeDriver: true,
          }),
          Animated.timing(pulseAnim, {
            toValue: 1,
            duration: 800,
            useNativeDriver: true,
          }),
        ]),
      )
      animation.start()
      return () => animation.stop()
    } else {
      pulseAnim.setValue(1)
    }
  }, [isTranscribing, pulseAnim])

  // Auto-scroll to bottom when transcript changes
  useEffect(() => {
    if (transcriptText && scrollViewRef.current) {
      scrollViewRef.current.scrollToEnd({animated: true})
    }
  }, [transcriptText])

  const handleStartTranscription = async () => {
    try {
      await CoreModule.setMicState(true, true, false)
      setIsTranscribing(true)
      Toast.show({type: "success", text1: "Transcription started"})
    } catch (error) {
      Toast.show({
        type: "error",
        text1: "Failed to start transcription",
        text2: error instanceof Error ? error.message : "Unknown error",
      })
    }
  }

  const handleStopTranscription = async () => {
    try {
      await CoreModule.setMicState(false, false, false)
      setIsTranscribing(false)
      Toast.show({type: "info", text1: "Transcription stopped"})
    } catch (error) {
      Toast.show({
        type: "error",
        text1: "Failed to stop transcription",
        text2: error instanceof Error ? error.message : "Unknown error",
      })
    }
  }

  const handleClearTranscript = () => {
    setTranscriptText("")
  }

  const handleRestartTranscriber = async () => {
    try {
      await CoreModule.restartTranscriber()
      Toast.show({type: "success", text1: "Transcriber restarted"})
    } catch (error) {
      Toast.show({
        type: "error",
        text1: "Failed to restart transcriber",
        text2: error instanceof Error ? error.message : "Unknown error",
      })
    }
  }

  // iOS gate
  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Live Transcription" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: COLORS.muted, textAlign: "center"}}>
            This feature requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const languageOptions: {key: Language; label: string}[] = [
    {key: "hebrew", label: "Hebrew"},
    {key: "english", label: "English"},
    {key: "auto", label: "Auto-detect"},
  ]

  return (
    <Screen preset="fixed" style={{backgroundColor: COLORS.background}}>
      <Header title="Live Transcription" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView
        style={{flex: 1}}
        contentContainerStyle={{padding: 16, gap: 16, paddingBottom: 32}}>
        {/* Language Selector */}
        <View style={styles.card}>
          <Text style={styles.cardTitle}>Language</Text>
          <View style={{flexDirection: "row", gap: 8, marginTop: 8}}>
            {languageOptions.map((lang) => (
              <TouchableOpacity
                key={lang.key}
                onPress={() => setSelectedLanguage(lang.key)}
                style={[
                  styles.languageButton,
                  selectedLanguage === lang.key && styles.languageButtonActive,
                ]}>
                <Text
                  style={[
                    styles.languageButtonText,
                    selectedLanguage === lang.key && styles.languageButtonTextActive,
                  ]}>
                  {lang.label}
                </Text>
              </TouchableOpacity>
            ))}
          </View>
        </View>

        {/* Start / Stop Button */}
        <TouchableOpacity
          onPress={isTranscribing ? handleStopTranscription : handleStartTranscription}
          style={[
            styles.actionButton,
            {backgroundColor: isTranscribing ? COLORS.danger : COLORS.accent},
          ]}
          activeOpacity={0.7}>
          <Text style={styles.actionButtonText}>
            {isTranscribing ? "Stop Transcription" : "Start Transcription"}
          </Text>
        </TouchableOpacity>

        {/* Live Transcription Area */}
        <View style={styles.card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <Text style={styles.cardTitle}>Transcription</Text>
            <View style={{flexDirection: "row", gap: 8}}>
              <TouchableOpacity onPress={handleRestartTranscriber} style={styles.smallButton}>
                <Text style={styles.smallButtonText}>Restart ASR</Text>
              </TouchableOpacity>
              <TouchableOpacity onPress={handleClearTranscript} style={styles.smallButton}>
                <Text style={styles.smallButtonText}>Clear</Text>
              </TouchableOpacity>
            </View>
          </View>

          <View style={styles.transcriptArea}>
            <ScrollView
              ref={scrollViewRef}
              style={{maxHeight: 200}}
              nestedScrollEnabled>
              {isTranscribing && !transcriptText ? (
                <View style={{flexDirection: "row", alignItems: "center", gap: 8}}>
                  <Animated.View
                    style={[
                      styles.pulsingDot,
                      {opacity: pulseAnim},
                    ]}
                  />
                  <Text style={{color: COLORS.text, fontSize: 14}}>Listening...</Text>
                </View>
              ) : transcriptText ? (
                <Text style={{color: COLORS.text, fontSize: 14, lineHeight: 22}}>
                  {transcriptText}
                </Text>
              ) : (
                <Text style={{color: COLORS.muted, fontSize: 14, fontStyle: "italic"}}>
                  Transcription will appear here...
                </Text>
              )}
            </ScrollView>
          </View>
        </View>

        {/* Send to Glasses Toggle */}
        <View style={styles.card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={styles.cardTitle}>Send to Glasses</Text>
              <Text style={{fontSize: 13, color: COLORS.muted, marginTop: 4}}>
                Show live transcription on your G1 display in real time
              </Text>
            </View>
            <Switch value={sendToGlasses} onValueChange={(val) => setSendToGlasses(val)} />
          </View>
        </View>

        {/* Privacy Note */}
        <View style={{paddingHorizontal: 4, paddingTop: 4}}>
          <Text style={{fontSize: 12, color: COLORS.muted, lineHeight: 18}}>
            Requires microphone permission. Transcription uses on-device ASR for privacy.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: COLORS.card,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.border,
  },
  cardTitle: {
    fontSize: 15,
    fontWeight: "600",
    color: COLORS.text,
  },
  languageButton: {
    flex: 1,
    paddingVertical: 10,
    borderRadius: 8,
    backgroundColor: COLORS.background,
    borderWidth: 1,
    borderColor: COLORS.border,
    alignItems: "center",
  },
  languageButtonActive: {
    backgroundColor: COLORS.accent,
    borderColor: COLORS.accent,
  },
  languageButtonText: {
    fontSize: 13,
    fontWeight: "500",
    color: COLORS.muted,
  },
  languageButtonTextActive: {
    color: "#FFFFFF",
  },
  actionButton: {
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: "center",
  },
  actionButtonText: {
    color: "#FFFFFF",
    fontSize: 16,
    fontWeight: "700",
  },
  smallButton: {
    backgroundColor: COLORS.background,
    borderRadius: 6,
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderWidth: 1,
    borderColor: COLORS.border,
  },
  smallButtonText: {
    fontSize: 12,
    color: COLORS.text,
  },
  transcriptArea: {
    marginTop: 12,
    backgroundColor: COLORS.background,
    borderRadius: 8,
    padding: 12,
    minHeight: 100,
    borderWidth: 1,
    borderColor: COLORS.border,
  },
  pulsingDot: {
    width: 10,
    height: 10,
    borderRadius: 5,
    backgroundColor: COLORS.accent,
  },
})
