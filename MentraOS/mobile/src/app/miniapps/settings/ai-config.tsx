import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, TextInput, Platform, TouchableOpacity, Dimensions} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Icon, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"
import {ThemedSlider} from "@/components/settings/ThemedSlider"

const {width: SCREEN_WIDTH} = Dimensions.get("window")

const PROVIDERS = [
  {id: "gemini", label: "Google Gemini", desc: "Gemini 2.5 Flash -- free tier"},
  {id: "groq", label: "Groq / Llama 3.3", desc: "Llama 3.3 70B -- free tier"},
]

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

export default function AIConfigScreen() {
  const {theme} = useAppTheme()
  const {goBack} = useNavigationHistory()

  const [aiEnabled, setAiEnabled] = useSetting(SETTINGS.ai_enabled.key)
  const [provider, setProvider] = useSetting(SETTINGS.ai_provider.key)
  const [apiKey, setApiKey] = useSetting(SETTINGS.ai_api_key.key)
  const [systemPrompt, setSystemPrompt] = useSetting(SETTINGS.ai_system_prompt.key)

  const [isActive, setIsActive] = useState(false)
  const [queryText, setQueryText] = useState("")
  const [history, setHistory] = useState<Array<{role: string; content: string}>>([])
  const [voiceWakeUp, setVoiceWakeUp] = useState(false)
  const [readingSpeed, setReadingSpeed] = useState(200)

  useEffect(() => {
    checkActiveState()
  }, [])

  const checkActiveState = async () => {
    try {
      const active = await CoreModule.isAIActive()
      setIsActive(active)
      if (active) {
        const h = await CoreModule.getAIConversationHistory()
        setHistory(h)
      }
    } catch {}
  }

  const toggleAI = async (value: boolean) => {
    try {
      if (value) await CoreModule.activateAI()
      else await CoreModule.deactivateAI()
      setIsActive(value)
      setAiEnabled(value)
      Toast.show({type: value ? "success" : "info", text1: value ? "AI activated" : "AI deactivated"})
    } catch {
      Toast.show({type: "error", text1: "Failed to toggle AI"})
    }
  }

  const selectProvider = async (id: string) => {
    setProvider(id)
    try {
      await CoreModule.setAIProvider(id)
      Toast.show({type: "success", text1: `Provider set to ${id}`})
    } catch {}
  }

  const sendQuery = async () => {
    if (!queryText.trim()) return
    try {
      await CoreModule.sendAITextQuery(queryText)
      setQueryText("")
      Toast.show({type: "success", text1: "Query sent to glasses"})
      setTimeout(async () => {
        const h = await CoreModule.getAIConversationHistory()
        setHistory(h)
      }, 3000)
    } catch {
      Toast.show({type: "error", text1: "Failed to send query"})
    }
  }

  const clearHistory = async () => {
    try {
      await CoreModule.clearAIHistory()
      setHistory([])
      Toast.show({type: "info", text1: "History cleared"})
    } catch {}
  }

  if (Platform.OS === "ios") {
    return (
      <Screen preset="fixed">
        <Header title="Even AI" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: "#888", textAlign: "center"}}>
            AI assistant requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Even AI" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* AI Engine Selection */}
        <SectionHeader title="AI Engine" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          {PROVIDERS.map((p, index) => (
            <TouchableOpacity
              key={p.id}
              onPress={() => selectProvider(p.id)}
              style={{
                flexDirection: "row",
                alignItems: "center",
                justifyContent: "space-between",
                paddingVertical: 16,
                paddingHorizontal: 16,
                borderBottomWidth: index < PROVIDERS.length - 1 ? 0.5 : 0,
                borderBottomColor: "#333",
              }}>
              <View>
                <Text style={{color: "#E8E8E8", fontSize: 15}}>{p.label}</Text>
                <Text style={{color: "#666", fontSize: 11, marginTop: 2}}>{p.desc}</Text>
              </View>
              {provider === p.id ? (
                <Icon name="check" size={20} color="#FEF991" />
              ) : (
                <View style={{width: 20, height: 20, borderRadius: 10, borderWidth: 1.5, borderColor: "#555"}} />
              )}
            </TouchableOpacity>
          ))}
        </View>

        {/* Voice Wake Up */}
        <SectionHeader title="Voice Wake Up (Beta)" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row", justifyContent: "space-between", alignItems: "center",
            paddingVertical: 14, paddingHorizontal: 16,
          }}>
            <Text style={{color: "#E8E8E8", fontSize: 15}}>"Hey Even"</Text>
            <Switch value={voiceWakeUp} onValueChange={(val) => {
              setVoiceWakeUp(val)
              CoreModule.update("core", {ai_voice_wake: val}).catch(() => {})
            }} />
          </View>
        </View>
        <Text style={{fontSize: 12, color: "#666", marginTop: 6, marginLeft: 4, lineHeight: 18}}>
          Say "Hey Even" when Dashboard is on to activate AI.{"\n"}
          Voice wake-up can use more battery.
        </Text>

        {/* Reading Speed */}
        <SectionHeader title="Reading Speed" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <View style={{flexDirection: "row", gap: 8, marginBottom: 10}}>
            {[{label: "Slow", wpm: 80}, {label: "Normal", wpm: 150}, {label: "Fast", wpm: 300}, {label: "Very Fast", wpm: 500}].map((s) => (
              <TouchableOpacity
                key={s.wpm}
                onPress={() => {
                  setReadingSpeed(s.wpm)
                  CoreModule.update("core", {ai_reading_speed: s.wpm}).catch(() => {})
                }}
                style={{
                  flex: 1,
                  backgroundColor: readingSpeed === s.wpm ? "#3A3820" : "#1C1C1E",
                  borderRadius: 8,
                  paddingVertical: 10,
                  alignItems: "center",
                }}>
                <Text style={{
                  color: readingSpeed === s.wpm ? "#FEF991" : "#888",
                  fontSize: 11, fontWeight: "600",
                }}>{s.label}</Text>
              </TouchableOpacity>
            ))}
          </View>
          <Text style={{color: "#888", fontSize: 12, textAlign: "center"}}>
            Reading Speed: {readingSpeed} wpm
          </Text>
        </View>

        {/* API Key */}
        <SectionHeader title="API Key" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <Text style={{fontSize: 12, color: "#666", marginBottom: 8}}>
            {provider === "gemini"
              ? "Get a free key at ai.google.dev"
              : "Get a free key at console.groq.com"}
          </Text>
          <TextInput
            value={typeof apiKey === "string" ? apiKey : ""}
            onChangeText={(key) => {
              setApiKey(key)
              CoreModule.setAIApiKey(key).catch(() => {})
            }}
            placeholder="Enter API key"
            placeholderTextColor="#555"
            secureTextEntry
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 14,
              color: "#E8E8E8",
            }}
          />
        </View>

        {/* System Prompt */}
        <SectionHeader title="System Prompt" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={typeof systemPrompt === "string" ? systemPrompt : ""}
            onChangeText={(v) => setSystemPrompt(v)}
            multiline
            placeholder="Custom instructions for the AI..."
            placeholderTextColor="#555"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 13,
              color: "#E8E8E8",
              minHeight: 80,
              textAlignVertical: "top",
            }}
          />
        </View>

        {/* Test from Phone */}
        <SectionHeader title="Test Query" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <TextInput
            value={queryText}
            onChangeText={setQueryText}
            placeholder="Type a question..."
            placeholderTextColor="#555"
            style={{
              backgroundColor: "#1C1C1E",
              borderRadius: 8,
              padding: 12,
              fontSize: 14,
              color: "#E8E8E8",
            }}
          />
          <TouchableOpacity
            onPress={sendQuery}
            style={{
              backgroundColor: "#3A3820",
              borderRadius: 8,
              padding: 12,
              alignItems: "center",
              marginTop: 10,
            }}>
            <Text style={{color: "#FEF991", fontWeight: "600"}}>Send to Glasses</Text>
          </TouchableOpacity>
        </View>

        {/* Conversation History */}
        <SectionHeader title={`Conversation (${history.length})`} />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          {history.length === 0 ? (
            <View style={{padding: 16}}>
              <Text style={{fontSize: 12, color: "#666", fontStyle: "italic"}}>
                No conversation yet. Use voice (long press left TouchBar) or text above.
              </Text>
            </View>
          ) : (
            <>
              {history.slice(-6).map((msg, i) => (
                <View key={i} style={{
                  paddingVertical: 10, paddingHorizontal: 16,
                  borderTopWidth: i > 0 ? 0.5 : 0,
                  borderTopColor: "#333",
                }}>
                  <Text style={{
                    fontSize: 11, fontWeight: "600",
                    color: msg.role === "user" ? "#FEF991" : "#E8E8E8",
                  }}>
                    {msg.role === "user" ? "You" : "AI"}
                  </Text>
                  <Text style={{fontSize: 12, color: "#999", marginTop: 2}} numberOfLines={3}>
                    {msg.content}
                  </Text>
                </View>
              ))}
              <TouchableOpacity onPress={clearHistory} style={{padding: 12, alignItems: "center"}}>
                <Text style={{fontSize: 12, color: "#FF6B6B"}}>Clear History</Text>
              </TouchableOpacity>
            </>
          )}
        </View>

        {/* AI Toggle */}
        <View style={{marginTop: 20}}>
          <View style={{
            backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden",
            flexDirection: "row", justifyContent: "space-between", alignItems: "center",
            paddingVertical: 14, paddingHorizontal: 16,
          }}>
            <Text style={{color: "#E8E8E8", fontSize: 15}}>AI Active</Text>
            <Switch value={isActive} onValueChange={toggleAI} />
          </View>
        </View>

        {/* Instructions */}
        <View style={{padding: 8, marginTop: 12}}>
          <Text style={{fontSize: 12, color: "#666", lineHeight: 20}}>
            <Text style={{fontWeight: "600", color: "#888"}}>On the glasses:</Text>
            {"\n"}Long press left TouchBar = start recording
            {"\n"}Release = send to AI
            {"\n"}Right tap = next page of response
            {"\n"}Left tap = previous page
            {"\n"}Double tap = exit AI view
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
