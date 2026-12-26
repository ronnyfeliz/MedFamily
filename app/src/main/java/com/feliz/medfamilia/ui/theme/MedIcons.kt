package com.feliz.medfamilia.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AppSettingsAlt
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff

/**
 * Biblioteca centralizada de iconografía vectorial de MedFamily sobre Material Symbols Rounded.
 * Evita mezclas entre estilos Filled/Sharp/Default, reemplaza iconos deprecados y prohíbe emojis en UI.
 */
object MedIcons {
    // Navegación
    val Home = Icons.Rounded.Home
    val Back = Icons.AutoMirrored.Rounded.ArrowBack
    val Forward = Icons.AutoMirrored.Rounded.ArrowForward
    val Menu = Icons.Rounded.Menu
    val Close = Icons.Rounded.Close
    val ChevronRight = Icons.AutoMirrored.Rounded.KeyboardArrowRight
    val Next = Icons.Rounded.ChevronRight
    val Previous = Icons.Rounded.ChevronLeft
    val ExpandMore = Icons.Rounded.ExpandMore
    val ExpandLess = Icons.Rounded.ExpandLess
    val OpenExternal = Icons.AutoMirrored.Rounded.OpenInNew
    val More = Icons.Rounded.MoreVert

    // Acciones CRUD y generales
    val Add = Icons.Rounded.Add
    val AddCircle = Icons.Rounded.AddCircle
    val Save = Icons.Rounded.Save
    val Edit = Icons.Rounded.Edit
    val Delete = Icons.Rounded.DeleteOutline
    val DeleteFilled = Icons.Rounded.Delete
    val DeleteForever = Icons.Rounded.DeleteForever
    val DeleteSweep = Icons.Rounded.DeleteSweep
    val Restore = Icons.Rounded.RestoreFromTrash
    val RestoreAction = Icons.Rounded.Restore
    val Archive = Icons.Rounded.Archive
    val Unarchive = Icons.Rounded.Unarchive
    val Confirm = Icons.Rounded.Check
    val CheckCircle = Icons.Rounded.CheckCircle
    val Cancel = Icons.Rounded.Cancel
    val DoneAll = Icons.Rounded.DoneAll
    val Undo = Icons.AutoMirrored.Rounded.Undo
    val Refresh = Icons.Rounded.Refresh
    val Clear = Icons.Rounded.CleaningServices
    val Search = Icons.Rounded.Search
    val Filter = Icons.Rounded.FilterAlt
    val FilterOff = Icons.Rounded.FilterAltOff
    val Sort = Icons.AutoMirrored.Rounded.Sort
    val Tune = Icons.Rounded.Tune
    val Copy = Icons.Rounded.ContentCopy
    val Download = Icons.Rounded.Download
    val FileDownload = Icons.Rounded.FileDownload
    val Upload = Icons.Rounded.FileUpload
    val Share = Icons.Rounded.Share
    val Send = Icons.AutoMirrored.Rounded.Send
    val Play = Icons.Rounded.PlayArrow
    val Attach = Icons.Rounded.AttachFile
    val ViewList = Icons.AutoMirrored.Rounded.ViewList
    val ViewGrid = Icons.Rounded.GridView
    val Visibility = Icons.Rounded.Visibility
    val VisibilityOff = Icons.Rounded.VisibilityOff
    val Swap = Icons.Rounded.SwapHoriz

    // Módulos clínicos y familiares
    val Medication = Icons.Rounded.Medication
    val MedicalServices = Icons.Rounded.MedicalServices
    val MedicalInfo = Icons.Rounded.MedicalInformation
    val Treatment = Icons.Rounded.Favorite
    val TreatmentBorder = Icons.Rounded.FavoriteBorder
    val Therapy = Icons.Rounded.AccessibilityNew
    val Hospital = Icons.Rounded.LocalHospital
    val Pharmacy = Icons.Rounded.LocalPharmacy
    val Stock = Icons.Rounded.Inventory2
    val ShoppingCart = Icons.Rounded.ShoppingCart
    val Patients = Icons.Rounded.People
    val Person = Icons.Rounded.Person
    val PersonAdd = Icons.Rounded.PersonAdd
    val Family = Icons.Rounded.Group
    val Groups = Icons.Rounded.Groups
    val Admin = Icons.Rounded.AdminPanelSettings
    val Appointment = Icons.AutoMirrored.Rounded.EventNote
    val EventAvailable = Icons.Rounded.EventAvailable
    val CalendarMonth = Icons.Rounded.CalendarMonth
    val CalendarToday = Icons.Rounded.CalendarToday
    val DateRange = Icons.Rounded.DateRange
    val Schedule = Icons.Rounded.Schedule
    val Alarm = Icons.Rounded.Alarm
    val Timer = Icons.Rounded.Timer
    val History = Icons.Rounded.History
    val Reports = Icons.Rounded.Assessment
    val Notes = Icons.Rounded.EditNote
    val Folder = Icons.Rounded.FolderCopy
    val Chat = Icons.AutoMirrored.Rounded.Chat
    val Pin = Icons.Rounded.PushPin
    val Star = Icons.Rounded.Star
    val StarBorder = Icons.Rounded.StarBorder
    val Image = Icons.Rounded.Image
    val Gallery = Icons.Rounded.PhotoLibrary

    // Cuenta, seguridad, sistema e información
    val Login = Icons.AutoMirrored.Rounded.Login
    val Logout = Icons.AutoMirrored.Rounded.ExitToApp
    val Profile = Icons.Rounded.AccountCircle
    val Badge = Icons.Rounded.Badge
    val Email = Icons.Rounded.Email
    val MarkRead = Icons.Rounded.MarkEmailRead
    val MarkUnread = Icons.Rounded.MarkEmailUnread
    val Phone = Icons.Rounded.Phone
    val Location = Icons.Rounded.LocationOn
    val Link = Icons.Rounded.Link
    val Public = Icons.Rounded.Public
    val Business = Icons.Rounded.Business
    val QrCode = Icons.Rounded.QrCode
    val Lock = Icons.Rounded.Lock
    val LockReset = Icons.Rounded.LockReset
    val Security = Icons.Rounded.Security
    val Shield = Icons.Rounded.HealthAndSafety
    val Verified = Icons.Rounded.VerifiedUser
    val PrivacyTip = Icons.Rounded.PrivacyTip
    val Policy = Icons.Rounded.Policy
    val Legal = Icons.Rounded.Gavel
    val Document = Icons.Rounded.Description
    val Receipt = Icons.AutoMirrored.Rounded.ReceiptLong
    val Code = Icons.Rounded.Code
    val Guide = Icons.AutoMirrored.Rounded.MenuBook
    val Help = Icons.AutoMirrored.Rounded.HelpOutline
    val Settings = Icons.Rounded.Settings
    val AppPermissions = Icons.Rounded.AppSettingsAlt
    val Notifications = Icons.Rounded.Notifications
    val NotificationsActive = Icons.Rounded.NotificationsActive
    val NotificationsNone = Icons.Rounded.NotificationsNone
    val NotificationsPaused = Icons.Rounded.NotificationsPaused
    val Palette = Icons.Rounded.Palette
    val DarkMode = Icons.Rounded.DarkMode
    val LightMode = Icons.Rounded.LightMode
    val Language = Icons.Rounded.Language
    val Sound = Icons.AutoMirrored.Rounded.VolumeUp
    val Vibration = Icons.Rounded.Vibration
    val Tag = Icons.Rounded.Tag
    val Info = Icons.Rounded.Info
    val Warning = Icons.Rounded.WarningAmber
    val Error = Icons.Rounded.ErrorOutline
    val Offline = Icons.Rounded.WifiOff
}
