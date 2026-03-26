import {TabList, Tabs, TabSlot, TabTrigger, TabTriggerSlotProps} from "expo-router/ui"
import {Pressable, View} from "react-native"

import {Icon, IconTypes, Text} from "@/components/ignite"
import {useAppTheme} from "@/contexts/ThemeContext"
import {translate} from "@/i18n"
import {SETTINGS, useSetting} from "@/stores/settings"
import {useSaferAreaInsets} from "@/contexts/SaferAreaContext"

type TabButtonProps = TabTriggerSlotProps & {
  iconName: IconTypes
  iconNameFilled: IconTypes
  label: string
}

export default function Layout() {
  const {theme} = useAppTheme()
  const {bottom} = useSaferAreaInsets()
  const [appSwitcherUi] = useSetting(SETTINGS.app_switcher_ui.key)

  function TabButton({iconName, iconNameFilled, isFocused, label, ...props}: TabButtonProps) {
    const displayIcon = isFocused ? iconNameFilled : iconName
    const activeColor = "#FEF991"
    const inactiveColor = "#666"
    const iconColor = isFocused ? activeColor : inactiveColor
    const textColor = isFocused ? activeColor : inactiveColor

    return (
      <Pressable
        {...props}
        className="flex-col flex-1 gap-1 justify-between items-center"
        style={{marginBottom: bottom}}>
        <View
          className="px-3 py-1 rounded-2xl"
          style={{backgroundColor: isFocused ? "#3A382020" : "transparent"}}>
          <Icon name={displayIcon} size={24} color={iconColor} />
        </View>
        <Text text={label} className="text-sm font-medium" style={{color: textColor}} />
      </Pressable>
    )
  }

  if (appSwitcherUi) {
    return (
      <Tabs>
        <TabSlot />
        <TabList className="h-0">
          <TabTrigger name="home" href="/home" asChild></TabTrigger>
        </TabList>
      </Tabs>
    )
  }

  return (
    <Tabs>
      <TabSlot />
      <TabList className="w-full pt-3 px-4" style={{backgroundColor: "#1C1C1E", borderTopWidth: 0.5, borderTopColor: "#333"}}>
        <TabTrigger name="home" href="/home" asChild>
          <TabButton iconName="house" iconNameFilled="house-filled" label={translate("navigation:home")} />
        </TabTrigger>
        <TabTrigger name="store" href="/store" asChild>
          <TabButton
            iconName="shopping-bag"
            iconNameFilled="shopping-bag-filled"
            label={translate("navigation:store")}
          />
        </TabTrigger>
        <TabTrigger name="account" href="/account" className="justify-center items-center" asChild>
          <TabButton iconName="user" iconNameFilled="user-filled" label={translate("navigation:account")} />
        </TabTrigger>
      </TabList>
    </Tabs>
  )
}
