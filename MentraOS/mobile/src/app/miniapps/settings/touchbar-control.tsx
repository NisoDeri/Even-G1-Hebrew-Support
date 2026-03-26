import {ScrollView, View} from "react-native"

import {Screen, Text, Header} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"

function ControlSection({title, items}: {title: string; items: {action: string; result: string}[]}) {
  return (
    <View style={{marginBottom: 24}}>
      <Text style={{color: "#E8E8E8", fontSize: 16, fontWeight: "600", marginBottom: 12}}>{title}</Text>
      {items.map((item, i) => (
        <View key={i} style={{
          flexDirection: "row",
          justifyContent: "space-between",
          paddingVertical: 10,
          borderTopWidth: i > 0 ? 0.5 : 0,
          borderTopColor: "#333",
        }}>
          <Text style={{color: "#999", fontSize: 14}}>{item.action}</Text>
          <Text style={{color: "#E8E8E8", fontSize: 14}}>{item.result}</Text>
        </View>
      ))}
    </View>
  )
}

export default function TouchBarControlScreen() {
  const {goBack} = useNavigationHistory()

  return (
    <Screen preset="fixed" className="px-0">
      <Header title="TouchBar Control" leftIcon="chevron-left" onLeftPress={goBack} />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        <Text style={{color: "#888", fontSize: 13, marginTop: 16, marginBottom: 20}}>Default</Text>

        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, padding: 16}}>
          <ControlSection
            title="Active Feature"
            items={[{action: "Double Tap", result: "Close Active Feature"}]}
          />

          <ControlSection
            title="Even AI"
            items={[
              {action: "Press & Hold Left", result: "Activate Even AI"},
              {action: "Tap Left", result: "Scroll Up Response"},
              {action: "Tap Right", result: "Scroll Down Response"},
            ]}
          />

          <ControlSection
            title="QuickNote"
            items={[{action: "Press & Hold Right", result: "Activate QuickNote"}]}
          />

          <ControlSection
            title="Dashboard"
            items={[
              {action: "Tap Left", result: "Enter Notification"},
              {action: "Tap Right", result: "Next Page"},
            ]}
          />

          <ControlSection
            title="Notification"
            items={[{action: "Tap Left", result: "Next Notification"}]}
          />

          <ControlSection
            title="Teleprompt"
            items={[
              {action: "Tap Left", result: "Scroll Up"},
              {action: "Tap Right", result: "Scroll Down"},
            ]}
          />

          <ControlSection
            title="Navigation"
            items={[
              {action: "Head Up", result: "Map Overview"},
              {action: "Head Down", result: "Turn-by-turn"},
              {action: "Tap Left", result: "Previous Step"},
              {action: "Tap Right", result: "Next Step"},
            ]}
          />

          <ControlSection
            title="Silent Mode"
            items={[{action: "Triple Tap", result: "Toggle Silent Mode"}]}
          />
        </View>
      </ScrollView>
    </Screen>
  )
}
