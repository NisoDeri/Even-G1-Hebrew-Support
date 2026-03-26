import {Platform, View, TouchableOpacity, ScrollView} from "react-native"

import {ProfileCard} from "@/components/account/ProfileCard"
import {VersionInfo} from "@/components/dev/VersionInfo"
import {Icon, Screen, Text, Header} from "@/components/ignite"
import {useNavigationHistory} from "@/contexts/NavigationHistoryContext"
import {useAppTheme} from "@/contexts/ThemeContext"
import {translate} from "@/i18n"
import {SETTINGS, useSetting} from "@/stores/settings"

function SectionHeader({title}: {title: string}) {
  return (
    <Text style={{color: "#888", fontSize: 13, fontWeight: "500", marginBottom: 8, marginTop: 20, marginLeft: 4}}>
      {title}
    </Text>
  )
}

function SettingsRow({label, onPress, icon, showChevron = true, destructive = false}: {
  label: string
  onPress?: () => void
  icon?: string
  showChevron?: boolean
  destructive?: boolean
}) {
  return (
    <TouchableOpacity
      onPress={onPress}
      disabled={!onPress}
      activeOpacity={0.6}
      style={{
        flexDirection: "row",
        justifyContent: "space-between",
        alignItems: "center",
        paddingVertical: 16,
        paddingHorizontal: 16,
        borderBottomWidth: 0.5,
        borderBottomColor: "#333",
      }}>
      <View style={{flexDirection: "row", alignItems: "center", gap: 12}}>
        {icon && <Icon name={icon as any} size={20} color={destructive ? "#FF6B6B" : "#888"} />}
        <Text style={{color: destructive ? "#FF6B6B" : "#E8E8E8", fontSize: 15}}>{label}</Text>
      </View>
      {showChevron && <Icon name="chevron-right" size={18} color="#555" />}
    </TouchableOpacity>
  )
}

export default function AccountPage() {
  const {theme} = useAppTheme()
  const {push} = useNavigationHistory()
  const [devMode] = useSetting(SETTINGS.dev_mode.key)
  const [superMode] = useSetting(SETTINGS.super_mode.key)

  return (
    <Screen preset="fixed" className="px-0">
      <Header leftTx="settings:title" />

      <ScrollView style={{flex: 1}} contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 40}}>
        <ProfileCard />

        <SectionHeader title="Account" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          <SettingsRow
            icon="circle-user"
            label={translate("settings:profileSettings")}
            onPress={() => push("/miniapps/settings/profile")}
          />
          <SettingsRow
            icon="message-2-star"
            label={translate("settings:feedback")}
            onPress={() => push("/miniapps/settings/feedback")}
          />
        </View>

        <SectionHeader title="App Settings" />
        <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
          {superMode && (
            <SettingsRow
              icon="sun"
              label={translate("settings:appAppearance")}
              onPress={() => push("/miniapps/settings/appearance")}
            />
          )}
          {(Platform.OS === "android" || superMode) && (
            <SettingsRow
              icon="bell"
              label={translate("settings:notificationsSettings")}
              onPress={() => push("/miniapps/settings/notifications")}
            />
          )}
          <SettingsRow
            icon="microphone"
            label={translate("deviceSettings:microphone")}
            onPress={() => push("/miniapps/settings/microphone")}
          />
          <SettingsRow
            icon="file-type-2"
            label={translate("settings:transcriptionSettings")}
            onPress={() => push("/miniapps/settings/transcription")}
          />
          <SettingsRow
            icon="shield-lock"
            label={translate("settings:privacySettings")}
            onPress={() => push("/miniapps/settings/privacy")}
          />
        </View>

        {devMode && (
          <>
            <SectionHeader title="Advanced" />
            <View style={{backgroundColor: "#2C2C2E", borderRadius: 12, overflow: "hidden"}}>
              <SettingsRow
                icon="user-code"
                label={translate("settings:developerSettings")}
                onPress={() => push("/miniapps/settings/developer")}
              />
            </View>
          </>
        )}

        <View style={{marginTop: 24}}>
          <VersionInfo />
        </View>
      </ScrollView>
    </Screen>
  )
}
