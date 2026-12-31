package com.example.dowatch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class AccountFragment : Fragment() {

    private lateinit var editCard: LinearLayout
    private lateinit var overlay: View
    private lateinit var profileImage: ImageView
    private lateinit var selectedImage: ImageView
    private lateinit var tapText: TextView
    private lateinit var nameText: TextView
    private lateinit var usernameInput: EditText

    private var selectedImageUri: Uri? = null

    private val closeEditCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            editCard.visibility = View.GONE
            overlay.visibility = View.GONE
            isEnabled = false
        }
    }

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedImageUri = uri
                selectedImage.setImageURI(uri)
                tapText.visibility = View.VISIBLE
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.activity_account, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Ensure content scrolls cleanly above the floating bottom navbar.
        val rootFrame = (view as? ViewGroup)?.getChildAt(0) as? FrameLayout
        val scrollView = rootFrame?.getChildAt(0) as? ScrollView
        scrollView?.apply {
            clipToPadding = false
            val bottomSpace = (110 * resources.displayMetrics.density).toInt()
            setPadding(paddingLeft, paddingTop, paddingRight, bottomSpace)

            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                val dy = scrollY - oldScrollY
                if (dy > 12) {
                    (activity as? MainActivity)?.setNavbarCompact(true)
                } else if (dy < -12) {
                    (activity as? MainActivity)?.setNavbarCompact(false)
                }
            }
        }

        val prefs = requireContext().getSharedPreferences("DowatchPrefs", Context.MODE_PRIVATE)

        val backbtn = view.findViewById<ImageButton>(R.id.Back)
        backbtn.visibility = View.GONE

        overlay = view.findViewById(R.id.overlay)
        editCard = view.findViewById(R.id.editcard)
        val editButton = view.findViewById<LinearLayout>(R.id.editbtn)
        val profileImageCard = view.findViewById<MaterialCardView>(R.id.profileImageCard)
        profileImage = view.findViewById(R.id.imageView2)
        selectedImage = view.findViewById(R.id.imgselected)
        tapText = view.findViewById(R.id.taptext)
        nameText = view.findViewById(R.id.name)
        usernameInput = view.findViewById(R.id.usrname)

        val cancelButton = view.findViewById<Button>(R.id.cancelReview)
        val updateButton = view.findViewById<Button>(R.id.updateReview)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, closeEditCallback)

        val nickname = prefs.getString("nickname", "") ?: ""
        nameText.text = nickname
        usernameInput.setText(nickname)

        loadProfileImage()
        updateDashboard(view)
        DashboardHelper.bindClicks(view) { sectionId ->
            (activity as? MainActivity)?.navigateToHomeSection(sectionId)
        }
        ThemeManager.bindThemePicker(view, requireActivity())

        profileImageCard.setOnClickListener {
            imagePicker.launch("image/*")
        }

        val about = view.findViewById<LinearLayout>(R.id.about)
        about.setOnClickListener {
            startActivity(Intent(requireContext(), About::class.java))
        }

        editButton.setOnClickListener {
            usernameInput.setText(prefs.getString("nickname", "") ?: "")
            selectedImageUri = null
            loadSelectedImage()
            editCard.visibility = View.VISIBLE
            overlay.visibility = View.VISIBLE
            closeEditCallback.isEnabled = true
        }

        selectedImage.setOnClickListener {
            imagePicker.launch("image/*")
        }

        cancelButton.setOnClickListener {
            selectedImageUri = null
            editCard.visibility = View.GONE
            overlay.visibility = View.GONE
            closeEditCallback.isEnabled = false
        }

        updateButton.setOnClickListener {
            val newName = usernameInput.text.toString().trim()

            if (newName.isBlank()) {
                usernameInput.error = "Enter a username"
                return@setOnClickListener
            }

            if (selectedImageUri != null) {
                val saved = saveProfileImage(selectedImageUri!!)

                if (!saved) {
                    Toast.makeText(
                        requireContext(),
                        "Could not save profile image",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
            }

            prefs.edit()
                .putString("nickname", newName)
                .apply()

            nameText.text = newName

            val file = File(requireContext().filesDir, "profile_picture.jpg")
            if (file.exists()) {
                profileImage.setImageURI(null)
                profileImage.setImageURI(Uri.fromFile(file))
            }

            editCard.visibility = View.GONE
            overlay.visibility = View.GONE
            closeEditCallback.isEnabled = false

            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE)
                    as InputMethodManager
            imm.hideSoftInputFromWindow(usernameInput.windowToken, 0)
            usernameInput.clearFocus()

            Toast.makeText(
                requireContext(),
                "Profile updated",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onResume() {
        super.onResume()
        val root = view ?: return
        val prefs = requireContext().getSharedPreferences("DowatchPrefs", Context.MODE_PRIVATE)
        nameText.text = prefs.getString("nickname", "") ?: ""
        loadProfileImage()
        updateDashboard(root)
    }

    private fun updateDashboard(root: View) {
        viewLifecycleOwner.lifecycleScope.launch {
            val app = requireActivity().application as Application
            val shows = app.database.showDao().getAllShows()
            DashboardHelper.update(root, shows)
        }
    }

    private fun saveProfileImage(uri: Uri): Boolean {
        return try {
            val destination = File(requireContext().filesDir, "profile_picture.jpg")
            requireContext().contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                }
            } ?: return false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun loadProfileImage() {
        val file = File(requireContext().filesDir, "profile_picture.jpg")
        if (file.exists()) {
            profileImage.setImageURI(null)
            profileImage.setImageURI(Uri.fromFile(file))
        } else {
            profileImage.setImageResource(R.drawable.round_account_circle_24)
        }
    }

    private fun loadSelectedImage() {
        val file = File(requireContext().filesDir, "profile_picture.jpg")
        if (file.exists()) {
            selectedImage.setImageURI(null)
            selectedImage.setImageURI(Uri.fromFile(file))
        } else {
            selectedImage.setImageDrawable(null)
        }
        tapText.visibility = View.VISIBLE
    }
}
