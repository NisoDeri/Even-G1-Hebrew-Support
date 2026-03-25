import CoreModule from "core"
import {useState, useEffect} from "react"
import {View, ScrollView, TextInput, Pressable, Platform, FlatList} from "react-native"
import Toast from "react-native-toast-message"

import {Screen, Text, Header, Switch} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {SETTINGS, useSetting} from "@/stores/settings"

const PROVIDERS = [
  {id: "gemini", label: "Google Gemini (free)", desc: "Gemini 2.5 Flash -- 10 RPM free tier"},
  {id: "groq", label: "Groq / Llama 3.3 (free)", desc: "Llama 3.3 70B -- 30 RPM free tier"},
]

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
      if (value) {
        await CoreModule.activateAI()
      } else {
        await CoreModule.deactivateAI()
      }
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

  const saveApiKey = async (key: string) => {
    setApiKey(key)
    try {
      await CoreModule.setAIApiKey(key)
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
        <Header title="AI Assistant" leftIcon="chevron-left" onLeftPress={goBack} />
        <View style={{flex: 1, justifyContent: "center", alignItems: "center", padding: 24}}>
          <Text style={{fontSize: 16, color: theme.colors.textDim, textAlign: "center"}}>
            AI assistant requires Android with Even Realities G1 glasses.
          </Text>
        </View>
      </Screen>
    )
  }

  const card = {
    backgroundColor: theme.colors.card,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: theme.colors.border,
  }

  return (
    <Screen preset="scroll">
      <Header title="AI Assistant" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{padding: 16, gap: 16}}>
        {/* Main Toggle */}
        <View style={card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", alignItems: "center"}}>
            <View style={{flex: 1, marginRight: 12}}>
              <Text style={{fontSize: 16, fontWeight: "600", color: theme.colors.text}}>AI Assistant</Text>
              <Text style={{fontSize: 13, color: theme.colors.textDim, marginTop: 4}}>
                Long press left TouchBar on glasses to ask a question. Response displayed in Hebrew/English.
              </Text>
            </View>
            <Switch value={isActive} onValueChange={toggleAI} />
          </View>
        </View>

        {/* Provider Selection */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>LLM Provider</Text>
          {PROVIDERS.map((p) => (
            <Pressable
              key={p.id}
              onPress={() => selectProvider(p.id)}
              style={{
                flexDirection: "row",
                alignItems: "center",
                paddingVertical: 10,
                borderTopWidth: 1,
                borderTopColor: theme.colors.border,
              }}>
              <View
                style={{
                  width: 20,
                  height: 20,
                  borderRadius: 10,
                  borderWidth: 2,
                  borderColor: provider === p.id ? theme.colors.primary : theme.colors.muted_foreground,
                  backgroundColor: provider === p.id ? theme.colors.primary : "transparent",
                  marginRight: 10,
                }}
              />
              <View style={{flex: 1}}>
                <Text style={{fontSize: 14, color: theme.colors.text}}>{p.label}</Text>
                <Text style={{fontSize: 11, color: theme.colors.textDim}}>{p.desc}</Text>
              </View>
            </Pressable>
          ))}
        </View>

        {/* API Key */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 4}}>API Key</Text>
          <Text style={{fontSize: 12, color: theme.colors.textDim, marginBottom: 8}}>
            {provider === "gemini"
              ? "Get a free key at ai.google.dev"
              : "Get a free key at console.groq.com"}
          </Text>
          <TextInput
            value={typeof apiKey === "string" ? apiKey : ""}
            onChangeText={saveApiKey}
            placeholder="Enter API key"
            placeholderTextColor={theme.colors.muted_foreground}
            secureTextEntry
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
            }}
          />
        </View>

        {/* System Prompt */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            System Prompt
          </Text>
          <TextInput
            value={typeof systemPrompt === "string" ? systemPrompt : ""}
            onChangeText={(v) => setSystemPrompt(v)}
            multiline
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 13,
              color: theme.colors.text,
              minHeight: 80,
            }}
          />
        </View>

        {/* Test Query */}
        <View style={card}>
          <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text, marginBottom: 8}}>
            Test Query (from phone)
          </Text>
          <TextInput
            value={queryText}
            onChangeText={setQueryText}
            placeholder="Type a question..."
            placeholderTextColor={theme.colors.muted_foreground}
            style={{
              borderWidth: 1,
              borderColor: theme.colors.border,
              borderRadius: 8,
              padding: 10,
              fontSize: 14,
              color: theme.colors.text,
            }}
          />
          <Pressable
            onPress={sendQuery}
            style={{
              backgroundColor: theme.colors.primary,
              borderRadius: 8,
              padding: 10,
              alignItems: "center",
              marginTop: 8,
            }}>
            <Text style={{color: theme.colors.primary_foreground, fontWeight: "600"}}>Send to Glasses</Text>
          </Pressable>
        </View>

        {/* Conversation History */}
        <View style={card}>
          <View style={{flexDirection: "row", justifyContent: "space-between", marginBottom: 8}}>
            <Text style={{fontSize: 14, fontWeight: "600", color: theme.colors.text}}>
              Conversation ({history.length})
            </Text>
            <Pressable onPress={clearHistory}>
              <Text style={{fontSize: 12, color: theme.colors.primary}}>Clear</Text>
            </Pressable>
          </View>
          {history.length === 0 ? (
            <Text style={{fontSize: 12, color: theme.colors.textDim, fontStyle: "italic"}}>
              No conversation yet. Use voice (long press left TouchBar) or text input above.
            </Text>
          ) : (
            history.slice(-10).map((msg, i) => (
              <View
                key={i}
                style={{
                  paddingVertical: 6,
                  borderTopWidth: i > 0 ? 1 : 0,
                  borderTopColor: theme.colors.border,
                }}>
                <Text style={{fontSize: 11, fontWeight: "600", color: msg.role === "user" ? theme.colors.primary : theme.colors.text}}>
                  {msg.role === "user" ? "You" : "AI"}
                </Text>
                <Text style={{fontSize: 12, color: theme.colors.textDim}} numberOfLines={3}>
                  {msg.content}
                </Text>
              </View>
            ))
          )}
        </View>

        {/* Instructions */}
        <View style={{padding: 4}}>
          <Text style={{fontSize: 12, color: theme.colors.textDim, lineHeight: 18}}>
            <Text style={{fontWeight: "600"}}>On the glasses:</Text>
            {"\n"}{"\u2022"} Long press left TouchBar = start recording
            {"\n"}{"\u2022"} Release = send to AI
            {"\n"}{"\u2022"} Right tap = next page of response
            {"\n"}{"\u2022"} Left tap = previous page
            {"\n"}{"\u2022"} Double tap = exit AI view
          </Text>
        </View>
      </ScrollView>
    </Screen>
  )
}
