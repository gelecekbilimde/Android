package org.gelecekbilimde.ui.fragments.marked

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import org.gelecekbilimde.R
import org.gelecekbilimde.data.entity.MarkedArticle
import org.gelecekbilimde.data.entity.MarkedVideo
import org.gelecekbilimde.data.model.SectionType
import org.gelecekbilimde.databinding.FragmentMarkedBinding
import org.gelecekbilimde.interfaces.ItemClickListener
import org.gelecekbilimde.ui.activitys.videoplayer.VideoPlayer
import org.gelecekbilimde.data.feed.ReadingList
import org.gelecekbilimde.ui.activitys.feed.FeedItemActivity
import org.gelecekbilimde.ui.adapters.FeedAdapter
import org.gelecekbilimde.ui.adapters.MarkedArticleAdapter
import org.gelecekbilimde.ui.adapters.MarkedVideosAdapter
import org.gelecekbilimde.util.ProgressDialog
import org.gelecekbilimde.util.announceScreenChange

/**
 *
 * @author ferhatozcelik
 * @since 2023-04-01
 */

@AndroidEntryPoint
class MarkedFragment : Fragment(R.layout.fragment_marked) {

    private val viewModel: MarkedViewModel by viewModels()
    private lateinit var binding: FragmentMarkedBinding
    private var progressDialog: ProgressDialog? = null
    /** 0: Makale, 1: Video, 2: Akış (sonra oku) */
    private var tab = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentMarkedBinding.inflate(inflater, container, false)
        initView()
        chengeView()
        return binding.root
    }

    private fun initView() {

        progressDialog = activity?.let { ProgressDialog(it) }
        progressDialog?.createProgressDialog()
        progressDialog?.attachTo(viewLifecycleOwner)
        viewModel.isProgressBarStatus.observe(viewLifecycleOwner) {
            if (it){
                progressDialog?.showDialog()
            }else{
                progressDialog?.cancelDelayDialog()
            }
        }

        binding.markedArticle.setOnClickListener {
            tab = 0
            chengeView()
        }

        binding.markedVideo.setOnClickListener {
            tab = 1
            chengeView()
        }

        binding.markedFeed.setOnClickListener {
            tab = 2
            chengeView()
        }

    }

    private fun chengeView() {
        val tabs = listOf(binding.markedArticle, binding.markedVideo, binding.markedFeed)
        tabs.forEachIndexed { index, view ->
            val selected = index == tab
            view.background = ContextCompat.getDrawable(requireContext(), if (selected) R.drawable.view_click_background else R.drawable.view_background)
            view.setTextColor(ContextCompat.getColor(requireContext(), if (selected) R.color.on_primary else R.color.color_primary))
        }
        when (tab) {
            1 -> {
                binding.markedTitle.text = context?.getString(R.string.videos)
                initMarkedVideo()
            }
            2 -> {
                binding.markedTitle.text = "Akıştan kaydedilenler"
                initMarkedFeed()
            }
            else -> {
                binding.markedTitle.text = context?.getString(R.string.article)
                initMarkedArticle()
            }
        }
        // Liste ya da boş ekran değişti: erişilebilirlik hizmetleri (Android 6) eski hâli görmesin.
        binding.root.announceScreenChange()
    }

    override fun onResume() {
        super.onResume()
        // Okuma sayfasında kaydedilen/kaldırılan içerikler listeye yansısın.
        if (tab == 2) {
            initMarkedFeed()
            binding.root.announceScreenChange()
        }
    }

    /** Akıştan "sonra oku" için kaydedilenler; dokununca okuma sayfası açılır (orada yeniden basınca kaldırılır). */
    private fun initMarkedFeed() {
        val adapter = FeedAdapter { FeedItemActivity.open(requireContext(), it) }
        // Liste her açılışta baştan kurulur; ekleme animasyonu gereksiz. Android 6'da gizli listeye eklenen
        // satırlar animasyonla görünmez kalıyordu.
        binding.markedList.itemAnimator = null
        binding.markedList.adapter = adapter
        binding.markedList.layoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, false)
        val items = ReadingList.all(requireContext())
        if (items.isNotEmpty()) {
            binding.noDataView.visibility = View.GONE
            binding.markedList.visibility = View.VISIBLE
            adapter.submitList(items)
        } else {
            binding.markedList.visibility = View.GONE
            binding.noDataView.visibility = View.VISIBLE
        }
    }

    private fun initMarkedArticle() {
        val adapter = MarkedArticleAdapter(requireContext(), articleItemClickListener, articleBookmarksItemClickListener)
        binding.markedList.adapter = adapter
        val linearLayoutManager= LinearLayoutManager(context, RecyclerView.VERTICAL, false)
        binding.markedList.layoutManager =linearLayoutManager
        viewModel.getMarkedArticle().observe(viewLifecycleOwner) {
            if (tab != 0) return@observe // başka sekmeye geçildiyse listeyi ezme
            if (it.isNotEmpty()){
                binding.noDataView.visibility = View.GONE
                binding.markedList.visibility = View.VISIBLE
                adapter.submitList(it)
            }else{
                binding.markedList.visibility = View.GONE
                binding.noDataView.visibility = View.VISIBLE
            }
        }
    }

    private fun initMarkedVideo() {
        val adapter = MarkedVideosAdapter(requireContext(), videoItemClickListener, videoBookmarksItemClickListener)
        binding.markedList.adapter = adapter
        val linearLayoutManager= LinearLayoutManager(context, RecyclerView.VERTICAL, false)
        binding.markedList.layoutManager =linearLayoutManager
        viewModel.getMarkedVideos().observe(viewLifecycleOwner) {
            if (tab != 1) return@observe
            if (it.isNotEmpty()){
                binding.noDataView.visibility = View.GONE
                binding.markedList.visibility = View.VISIBLE
                adapter.submitList(it)
            }else{
                binding.markedList.visibility = View.GONE
                binding.noDataView.visibility = View.VISIBLE
            }
        }
    }

    private val articleItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as MarkedArticle
            if (item.articleId != null) {
                val bundle = Bundle()
                bundle.putString("sectionType", SectionType.MARKED.toString())
                bundle.putInt("articleId", item.articleId!!)
                activity?.findNavController(R.id.navHostFragment)?.navigate(R.id.action_markedFragment_to_articleDetailFragment, bundle)
            }
        }
    }

    private val articleBookmarksItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as MarkedArticle
            viewModel.removeArticleBookmarks(item)
        }
    }

    private val videoItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as MarkedVideo
            if (item.videoId != null) {
                val intent = Intent(context, VideoPlayer::class.java)
                intent.putExtra("sectionType", SectionType.MARKED.toString())
                intent.putExtra("videoId", item.videoId!!)
                context?.startActivity(intent)
            }
        }
    }

    private val videoBookmarksItemClickListener = object : ItemClickListener {
        override fun onItemClick(objects: Any) {
            val item = objects as MarkedVideo
            viewModel.removeVideosBookmarks(item)
        }
    }

}