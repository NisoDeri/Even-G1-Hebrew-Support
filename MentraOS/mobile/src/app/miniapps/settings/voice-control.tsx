import {ScrollView, View, TouchableOpacity, Linking} from "react-native"

import {Screen, Text, Header, Icon} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

function VoiceCommandSection({title, icon, commands}: {title: string; icon: string; commands: string[]}) {
  return (
    <View style={{
      paddingVertical: 16, paddingHorizontal: 16,
      borderBottomWidth: 0.5, borderBottomColor: "#333",
    }}>
      <View style={{flexDirection: "row", alignItems: "center", gap: 10, marginBottom: 10}}>
        <Icon name={icon as any} size={20} color="#888" />
        <Text style={{color: "#E8E8E8", fontSize: 15, fontWeight: "600"}}>{title}</Text>
      </View>
      {commands.map((cmd, i) => (
        <Text key={i} style={{color: "#999", fontSize: 13, marginLeft: 30, marginTop: 4, lineHeight: 20}}>
          "{cmd}"
        </Text>
      ))}
    </View>
  )
}

export default function VoiceControlScreen() {
  const {goBack} = useNavigationHistory()

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="Voice Control" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        {/* Voice Wake Up */}
        <Text style={{color: "#888", fontSize: 13, marginTop: 16, marginBottom: 8}}>Voice Wake Up (Beta)</Text>
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <View style={{
            flexDirection: "row", alignItems: "center", gap: 10,
            paddingVertical: 14, paddingHorizontal: 16,
          }}>
            <Icon name="microphone" size={20} color="#888" />
            <Text style={{color: "#E8E8E8", fontSize: 15, flex: 1}}>
              Say "Hey Even" when Dashboard is on.
            </Text>
          </View>
        </View>

        {/* Voice Commands */}
        <Text style={{color: "#888", fontSize: 13, marginTop: 20, marginBottom: 8}}>Voice Command Examples</Text>
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <VoiceCommandSection
            title="Translate"
            icon="language"
            commands={[
              "Start Translate",
              "Translate from [Original Language] to [Translated Language]",
            ]}
          />
          <VoiceCommandSection
            title="Navigate"
            icon="locate"
            commands={[
              "Navigate to Home",
              "Navigate to Office by [Method of Travel]",
            ]}
          />
          <VoiceCommandSection
            title="Teleprompt"
            icon="menu"
            commands={["Start Teleprompt"]}
          />
          <VoiceCommandSection
            title="Transcribe"
            icon="microphone"
            commands={[
              "Start Transcribe",
              "Transcribe in [Language]",
            ]}
          />
          <VoiceCommandSection
            title="Silent Mode"
            icon="moon"
            commands={["Silent Mode"]}
          />
        </View>

        <TouchableOpacity
          onPress={() => Linking.openURL("https://www.evenrealities.com/support")}
          style={{padding: 8, marginTop: 16, alignItems: "center"}}>
          <Text style={{color: "#FEF991", fontSize: 13}}>Learn More</Text>
        </TouchableOpacity>
      </ScrollView>
    </Screen>
  )
}
